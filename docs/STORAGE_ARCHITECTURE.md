# KubeMC — Storage Architecture

This document describes the storage architecture of KubeMC: what components
are used, why they were chosen, how they map to deployment modes, and what
each layer is responsible for.

This document is a companion to `OPERATOR_ARCHITECTURE.md` (operator bounded contexts).
It covers infrastructure-level storage decisions, not CRD design.

---

## 1. Design Principles

The storage stack was designed around three constraints:

- **Single node must work out of the box** — no minimum node count, no
  complex bootstrapping
- **Multi node must provide HA with minimal latency** — fast failover,
  data locality, replication
- **Consistent stack across both modes** — same components, same operator
  logic, different topology

The result: the same four components are used in both modes. The operator
changes their topology, not the architecture.

---

## 2. Storage Layers

KubeMC storage is divided into four distinct layers, each handled by a
dedicated component:

```
┌─────────────────────────────────────────────────────┐
│                  KubeMC Storage                      │
│                                                      │
│  Block PVC     →  Longhorn                           │
│  Object (S3)   →  Garage                            │
│  OCI Registry  →  Zot  (backed by Garage)           │
│  Logs          →  Loki (backed by Garage)           │
└─────────────────────────────────────────────────────┘
```

Each component does one thing and does not overlap with others.

---

## 3. Components

### 3.1 Longhorn — Block Storage

**What it provides:** Kubernetes-native block storage (PVC, RWO).

**Used for:**
- Live world data (`/world/`) — active read/write by Minecraft server
- PostgreSQL data (Console backend database)
- Infinispan persistence

**Why Longhorn over alternatives:**

| | Longhorn | Rook-Ceph | Local Path |
|---|---|---|---|
| Min nodes | 1 | 3 (hard) | 1 |
| RAM overhead | ~300MB total | 4–8GB | ~0MB |
| Deploy time | 2–3 min | 10–20 min | instant |
| `dataLocality` | Yes | No | n/a |
| HA failover | ~15–30s | ~30–60s | No |
| k8s-native | Yes (CNCF) | Via operator | Yes |
| Backup to S3 | Yes (native) | Via RGW | No |

`dataLocality: best-effort` is the key feature for Minecraft: Longhorn
keeps one replica on the same node as the Pod. The server reads world
files from local disk — latency is equivalent to a direct disk access.
The second replica syncs asynchronously over the network without blocking
writes.

**Replica configuration:**

| Mode | Replicas | dataLocality |
|---|---|---|
| Single node | 1 | `strict-local` |
| Multi node (3+) | 2 | `best-effort` |

Replicas: 2 on 3 nodes is the correct HA configuration:
- Node 1: primary replica, Pod runs here (dataLocality)
- Node 2: secondary replica (sync)
- Node 3: standby, accepts Pod on failover

**Failover scenario:**
```
Node 1 dies (MC Server + world PVC)
    ↓ ~15–30 seconds
Operator detects failure
    ↓
Pod rescheduled to Node 3
    ↓
Longhorn mounts replica from Node 2
    ↓
Server is online, world is intact
```

**Longhorn also handles world backups** — native S3 backup target points
to Garage. Volume snapshots are taken by the operator before and after
each backup cycle (via RCON `save-all` + `save-off`).

### 3.2 Garage — Object Storage (S3)

**What it provides:** Lightweight S3-compatible object storage.

**Used for:**
- World backups (via Longhorn native backup to S3)
- Loki chunks backend (log storage)
- Zot OCI registry backend (plugin artifacts)

**Why Garage over MinIO:**

MinIO is designed for large-scale datacenter deployments. Its production
recommendation is 4 nodes × 4 disks with erasure coding. For a typical
KubeMC cluster (1–10 nodes, worlds of 1–50 GB), this is significant
overkill.

Garage is purpose-built for small and geo-distributed clusters:
- Single binary, no external dependencies
- ~50–100 MB RAM footprint (vs. MinIO's multi-GB)
- Deploys in seconds
- Full S3 API compatibility (buckets, multipart, presigned URLs)
- Tolerates node loss natively
- No minimum node requirement

**Bucket layout:**

```
Garage
├── bucket: kubemc-backups    ← Longhorn world snapshots
├── bucket: kubemc-loki       ← Loki log chunks
└── bucket: kubemc-registry   ← Zot OCI artifacts
```

One Garage cluster, three buckets, three use cases. The operator creates
all buckets on initial provisioning.

**Topology by mode:**

| Mode | Garage nodes | Replication factor |
|---|---|---|
| Single node | 1 | 1 (no redundancy) |
| Multi node (3+) | 3 | 2 |

Garage joins new nodes automatically. When the cluster expands from 1 to
3 nodes, the operator updates the replication factor and Garage
redistributes data without downtime.

### 3.3 Zot — OCI Registry

**What it provides:** OCI-compliant artifact registry for plugin JARs.

**Used for:** Storing and distributing plugin, mod, and resource pack
artifacts (JAR files) to Minecraft server pods.

**Why OCI for plugin artifacts:**

Plugin JARs are blobs with versions and tags — exactly what OCI registries
are designed for. The operator pushes a JAR as an OCI artifact on
`PluginArtifact` reconciliation. On server start, an init container pulls
the required JARs into `/plugins/`.

This eliminates the need for a separate artifact storage mechanism. Every
Kubernetes cluster already has or can have an OCI registry. Versioning,
garbage collection, and content addressing are handled by the registry
protocol itself.

**Why Zot:**
- CNCF Sandbox project (not legacy Docker Registry v2)
- Written specifically for the OCI Distribution Spec
- Native S3 storage backend support
- Single binary, minimal resource usage
- No required external dependencies (unlike Harbor which needs PostgreSQL + Redis)

**Zot → Garage integration:**

```yaml
# Zot storage config (managed by KubeMC operator)
storage:
  storageDriver:
    name: s3
    endpoint: http://garage.kubemc-system:3900
    bucket: kubemc-registry
    forcepathstyle: true
```

Zot itself is stateless — all data lives in Garage. Zot pods can be
restarted or rescheduled freely.

### 3.4 Loki — Log Aggregation

**What it provides:** Log collection, storage, and query for Minecraft
server and proxy pods.

**Used for:** Aggregating stdout/stderr logs from all server and proxy
containers, exposed via KubeMC Console.

**Loki → Garage integration:**

Loki ingesters buffer log chunks in memory and flush to S3 (Garage) in
batches every `chunk_idle_period` (default: 30 minutes) or when a chunk
reaches its size limit.

This means Garage sees only infrequent batch writes — not per-line log
writes. The latency of Garage for log storage is completely irrelevant to
runtime performance.

```
MC Server stdout
    ↓
Promtail / Vector (log collector)
    ↓
Loki Ingester (RAM buffer, ~30 min)
    ↓ flush
Garage (kubemc-loki bucket)
    ↓ query
KubeMC Console
```

Local filesystem as a Loki backend is not used — it would risk log loss
on Pod crash and complicates Loki horizontal scaling.

---

## 4. Deployment Modes

### 4.1 Single Node

```
┌─────────────────────────────────────────┐
│              Single Node                 │
│                                          │
│  Longhorn  replicas: 1                   │
│            dataLocality: strict-local    │
│                                          │
│  Garage    nodes: 1                      │
│            replication: 1               │
│                                          │
│  Zot       stateless, backed by Garage  │
│  Loki      stateless, backed by Garage  │
└─────────────────────────────────────────┘
```

No HA in single-node mode — this is expected. The stack still provides:
- Persistent world data via Longhorn PVC
- World backups to Garage on schedule
- Full log aggregation
- Plugin artifact management via OCI

### 4.2 Multi Node (3+ nodes)

```
┌─────────────────────────────────────────┐
│              Multi Node                  │
│                                          │
│  Longhorn  replicas: 2                   │
│            dataLocality: best-effort     │
│            backup target: Garage         │
│                                          │
│  Garage    nodes: 3                      │
│            replication: 2               │
│                                          │
│  Zot       stateless, backed by Garage  │
│  Loki      stateless, backed by Garage  │
└─────────────────────────────────────────┘
```

Full HA: loss of any single node does not cause downtime. World data
survives node failure via Longhorn replica failover (~15–30s). Object
storage survives node failure via Garage replication factor 2.

### 4.3 Scaling from Single to Multi Node

The operator detects available nodes and adjusts topology automatically:

```
Single node (Longhorn replicas: 1, Garage nodes: 1)
    ↓ add node
2 nodes  (Longhorn replicas: 1, Garage nodes: 2)
    ↓ add node
3 nodes  (Longhorn replicas: 2, Garage nodes: 3) ← full HA
```

Data is redistributed live by both Longhorn and Garage without downtime.
No operator reconfiguration is required from the user.

### 4.4 Bring Your Own (External)

Users with existing storage infrastructure can provide external endpoints:

```yaml
apiVersion: kubemc.io/v1
kind: KubeMCConfig
spec:
  storage:
    block:
      storageClassName: my-existing-csi   # any CSI driver
    object:
      endpoint: https://s3.amazonaws.com
      bucket: my-kubemc-bucket
      credentialsSecret: my-s3-secret
```

KubeMC does not manage external storage. It only consumes it via standard
interfaces (CSI for block, S3 API for object).

---

## 5. What KubeMC Does NOT Manage

**Databases** — KubeMC does not deploy, manage, or adapt databases at
all (see `OPERATOR_ARCHITECTURE.md` §3). Plugins that need a database use a
user-provided Secret pointing to whatever the user runs externally
(CloudNativePG, AWS RDS, Percona, plain Postgres, etc.).

**Rook-Ceph** — Not included as a managed component. Users who already
have Ceph can provide it as an external CSI backend. KubeMC will not
deploy Ceph — the operational overhead is not justified for the typical
workload scale.

**Live world data in S3** — World files are not mounted from S3 via FUSE
or any S3-backed filesystem. Minecraft performs random read/write on
region files (`.mca`) every tick. S3 object semantics (put/get of full
objects) combined with FUSE overhead would degrade TPS unacceptably.
S3 (Garage) is used only for cold backup storage.

---

## 6. Resource Overhead

Approximate per-cluster overhead for the storage stack:

| Component | RAM | Notes |
|---|---|---|
| Longhorn Manager | ~150MB | One per cluster |
| Longhorn Agent | ~50MB | One per node |
| Garage | ~50–100MB | Per node |
| Zot | ~50MB | Stateless, 1–2 replicas |
| Loki | ~200–500MB | Depends on ingestion rate |
| **Total (3 nodes)** | **~900MB–1.2GB** | Full stack |

Compare with Rook-Ceph alone: 4–8 GB for the control plane components,
before any workload data.

---

## 7. Key Design Decisions

**Why Longhorn instead of Rook-Ceph for block storage:**
Ceph requires a minimum of 3 nodes and consumes 4–8 GB RAM just for
infrastructure. Longhorn works on a single node, consumes ~300 MB total,
deploys in minutes, and provides `dataLocality` which is critical for
Minecraft's random read/write pattern.

**Why Garage instead of MinIO for object storage:**
MinIO's production requirements (4 nodes × 4 disks) are mismatched for
typical KubeMC deployments. Garage achieves the same S3 API surface area
with a single binary, minimal RAM, and no minimum node count.

**Why Longhorn is used even on single node (not Local Path Provisioner):**
Consistency. The operator uses one code path for PVC management regardless
of deployment mode. Longhorn on a single node with `replicas: 1` has
negligible overhead compared to Local Path Provisioner, but eliminates
conditional logic in the operator and provides uniform observability
(Longhorn UI, backup integration) across all modes.

**Why OCI registry for plugin artifacts instead of S3:**
Plugins are versioned blobs with tags — the OCI distribution model maps
directly to this. The registry protocol provides content addressing,
garbage collection, and pull-through caching. It reuses existing cluster
infrastructure (every cluster has a registry or access to one) and
eliminates a separate storage abstraction for artifacts.

**Why world data is not stored live in S3:**
S3 semantics are incompatible with Minecraft's I/O pattern. Region files
require byte-level random access; S3 requires full object reads and writes.
FUSE-based S3 filesystems paper over this but introduce latency measured
in tens to hundreds of milliseconds per write — unacceptable for a system
with a 50ms tick budget.

**Why Garage is the single S3 backend for all consumers:**
Loki, Zot, and Longhorn backup all speak S3. Running one Garage cluster
with three buckets is operationally simpler than running three separate
storage systems. The operator manages all three buckets from a single
Garage provisioning step.