# KubeMC Operator — Architecture

This document describes the architecture of the KubeMC operator: bounded
contexts, CRDs, code organization principles, and key design decisions.

This document is a companion to `STORAGE_ARCHITECTURE.md`. The storage
document covers infrastructure-level storage decisions (Longhorn, Garage,
Zot, Loki). This document covers the operator itself — its CRDs, controllers,
and domain model.

---

## 1. What is KubeMC

KubeMC is a Kubernetes-native platform for managing Minecraft infrastructure:
servers, proxies, plugins, mods, and related resources. The goal is
declarative management of the entire stack through CRDs, without hacks around
`itzg/docker-minecraft-server` and without being locked into a single server
core type.

Main components:

- **Operator** — built on Quarkus (Java), contains all controllers
- **Console** — Frontend (Nuxt + Vue + Nuxt UI 4) + Backend (Quarkus)

This document covers only the **Operator**.

---

## 2. Core Idea — Lifecycle Managers

The operator architecture is built around the **Lifecycle Manager** pattern
(inspired by OLM — Operator Lifecycle Manager from Red Hat, but for Minecraft
artifacts).

The concept: for each artifact type (server core, proxy core, plugin, mod,
resource pack) there is a full chain of CRDs describing its lifecycle:

```
Catalog      → where to fetch from (source)
Artifact     → specific version from the catalog
Binding      → attachment of the artifact to a workload (server/proxy)
InstallPlan  → physical actions to apply the change
```

This model provides:

- Declarative description of "this server uses this plugin at this version"
- Automatic compatibility management (Paper 1.21 ↔ EssentialsX 2.20)
- Centralized catalog of all artifacts in the cluster
- Audit trail for every change via InstallPlan

**Lifecycle Managers** in this architecture are groups of Reconcilers inside
a single operator — not separate processes. The list:

| Lifecycle Manager              | Manages                                           |
|--------------------------------|---------------------------------------------------|
| ServerCoreLifecycleManager     | ServerCoreCatalog + ServerCoreArtifact            |
| ProxyCoreLifecycleManager      | ProxyCoreCatalog + ProxyCoreArtifact              |
| PluginLifecycleManager         | PluginCatalog + PluginArtifact + PluginBinding    |
| ModLifecycleManager            | ModCatalog + ModArtifact + ModBinding             |
| ResourcePackLifecycleManager   | ResourcePackCatalog + ResourcePackArtifact + ResourcePackBinding |
| StoreLifecycleManager          | ArtifactStore                                     |
| InstallPlanLifecycleManager    | InstallPlan                                       |

Lifecycle Managers are an architectural concept — not Java classes.
Each "Manager" is physically expressed as a sub-package inside
`application/` that groups the relevant Reconcilers. No wrapper class
is needed unless there is genuine cross-cutting logic (in which case
it belongs in `application/service/`).

---

## 3. Package Structure (DDD)

The code is organized by **Bounded Context**, not by object type.
Each context contains three layers:

- **`api/v1alpha1/`** — Fabric8 CRD envelope + Spec/Status/enums (flat).
  The wire contract with etcd. Bean-shaped classes (no-arg ctor + setters)
  because Jackson and JOSDK expect it.
- **`domain/`** — pure aggregates (records) and value objects. Zero
  `io.fabric8.*` / `io.javaoperatorsdk.*` imports; ArchUnit enforces this.
  State transitions are pure methods that return new instances.
- **`application/`** — Reconcilers, mappers (`toDomain` / `applyStatus`),
  dependent resources, and cross-aggregate services.

```
io.kubemc
├── artifact       # Catalog + Artifact + Binding + Config + Data + InstallPlan
├── backup         # ServerBackup, WorldBackup, BackupSchedule
├── config         # KubeMCConfig + KubeMCConsole (cluster platform singletons)
├── network        # ServerNetwork (routing proxy → servers)
├── proxy          # Proxy + ProxyPlugin + ProxyConfig + ProxyData
├── server         # Server + ServerPlugin + ServerMod + ServerResourcePack + ServerConfig + ServerData
├── storage        # ArtifactStore
└── world          # World
```

**Eight bounded contexts** — each self-contained with minimal overlap
in responsibility. Databases are out of scope (see §4.8).

---

## 4. Bounded Contexts — In Detail

### 4.1 `artifact/` — Heart of the System

The most complex context. Manages the full lifecycle of all artifacts:
cores, plugins, mods, resource packs.

```
artifact/
├── api/v1alpha1/
│   ├── servercore/
│   │   ├── ServerCoreArtifact
│   │   └── ServerCoreCatalog
│   ├── proxycore/
│   │   ├── ProxyCoreArtifact
│   │   └── ProxyCoreCatalog
│   ├── plugin/        # PluginArtifact / PluginCatalog / PluginBinding + Spec/Status
│   ├── mod/           # ModArtifact / ModCatalog / ModBinding + Spec/Status
│   ├── resourcepack/  # ResourcePackArtifact / ResourcePackCatalog / ResourcePackBinding + Spec/Status
│   └── installplan/   # InstallPlan + InstallAction / InstallActionType / InstallPhase / Spec / Status
├── domain/
│   ├── servercore/    # pure records (no Fabric8 / JOSDK imports)
│   ├── proxycore/
│   ├── plugin/
│   ├── mod/
│   ├── resourcepack/
│   └── installplan/
└── application/
    ├── servercore/
    │   ├── ServerCoreCatalogReconciler
    │   └── ServerCoreArtifactReconciler
    ├── proxycore/
    │   ├── ProxyCoreCatalogReconciler
    │   └── ProxyCoreArtifactReconciler
    ├── plugin/
    │   ├── PluginCatalogReconciler
    │   ├── PluginArtifactReconciler
    │   └── PluginBindingReconciler
    ├── mod/
    │   ├── ModCatalogReconciler
    │   ├── ModArtifactReconciler
    │   └── ModBindingReconciler
    ├── resourcepack/
    │   ├── ResourcePackCatalogReconciler
    │   ├── ResourcePackArtifactReconciler
    │   └── ResourcePackBindingReconciler
    ├── installplan/
    │   └── InstallPlanReconciler
    └── service/
        ├── ArtifactResolverService
        └── InstallPlanService
```

**Why core is split into Server/Proxy:**
They are architecturally symmetric (both are "cores" on which plugins run),
but they have different sources (PaperMC API vs Velocity downloads) and
different compatibility rules. Separate types are more honest and clearer.

**Why catalogs are NOT split into Server/Proxy for plugins:**
The source (e.g. Modrinth) is the same for both types. The distinction
lives at the artifact level via `PluginArtifact.spec.target: server | proxy`.
DRY.

**Why InstallPlan is a separate CRD:**
It provides an audit trail and the option for manual approval of large
changes. Consistent with OLM.

### 4.2 `server/` — Minecraft Server

```
server/
├── api/v1alpha1/      # Server / ServerConfig / ServerData / ServerPlugin / ServerMod / ServerResourcePack + Spec/Status
├── domain/            # Server (record) + ServerLifecycle + DeploymentReadiness
└── application/
    ├── ServerReconciler / ServerConfigReconciler / ServerDataReconciler
    ├── ServerPluginReconciler / ServerModReconciler / ServerResourcePackReconciler
    ├── ServerMapper            # toDomain / applyStatus
    └── ServerDeployment        # @KubernetesDependent
```

The class is named `Server`, but it registers in Kubernetes as
`kind: MinecraftServer` via `@Group` / `@Kind` annotations. This matters:
class names stay concise (we are already in the `server` package), while
the kind in Kubernetes is explicit.

`ServerPlugin`, `ServerMod`, and `ServerResourcePack` here are
**server-specific wrappers** (connections between a server and its
artifacts). Effectively they reference the corresponding `*Binding`
objects in `artifact/`.

### 4.3 `proxy/` — Minecraft Proxy

Fully symmetric to `server/` but for Velocity / BungeeCord / Waterfall.

```
proxy/
├── api/v1alpha1/      # Proxy / ProxyConfig / ProxyData / ProxyPlugin + Spec/Status
├── domain/            # Proxy / ProxyConfig / ProxyData / ProxyPlugin (records)
└── application/
    ├── ProxyReconciler / ProxyConfigReconciler / ProxyDataReconciler
    └── ProxyPluginReconciler
```

No `ProxyMod` — proxies don't support mods, they only work with
Bukkit/Velocity plugin APIs.

### 4.4 `network/` — Proxy ↔ Servers Routing

```
network/
├── api/v1alpha1/
│   ├── ServerNetwork / ServerNetworkSpec / ServerNetworkStatus
│   ├── BackendRef      # reference to a Server as a backend
│   ├── ForcedHost      # hostname-based routing
│   └── RoutingRule
├── domain/             # ServerNetwork (record)
└── application/
    └── ServerNetworkReconciler
```

Without this, it's unclear how a proxy learns about servers. `ServerNetwork`
declaratively describes the topology:

```yaml
kind: ServerNetwork
spec:
  proxyRef: main-proxy
  backends:
    - ref: lobby
      role: lobby
    - ref: survival-1
      role: gameplay
  forcedHosts:
    - hostname: creative.mc.example.com
      backend: creative-1
```

### 4.5 `storage/` — ArtifactStore

Logical abstraction over the physical storage of artifacts.
`ArtifactStore` is the operator's CRD — the physical backend is
Zot (OCI registry) running on top of Garage (S3), as described in
`STORAGE_ARCHITECTURE.md`.

```
storage/
├── api/v1alpha1/
│   ├── ArtifactStore / ArtifactStoreSpec / ArtifactStoreStatus
│   ├── StoreType       # enum: Shared | Distributed
│   ├── StoreVolume     # per-node volume info
│   └── StorageBackend  # OCI | NFS | CephFS | LocalPath
├── domain/             # ArtifactStore (record)
└── application/
    └── ArtifactStoreReconciler
```

**Conceptual separation:**

- `ArtifactStore` — the CRD / logical store a user works with
- Zot + Garage — the physical implementation behind it

A user creates an `ArtifactStore`, assigns artifacts to it via
`Artifact.spec.storeRef`, and the operator ensures artifacts land
in the correct Zot repository, backed by Garage.

**Multiple Stores** — users can create separate ones for different
purposes (modded servers separately, staging separately). They all
share the same Zot/Garage backend but live in different namespaces
or repositories inside Zot.

**Two operating modes for jar delivery to pods:**

1. **Shared** — single PVC with `ReadOnlyMany` access mode.
   Mounted by all servers; the operator populates it from Zot.
   Servers create symlinks to the jars they need. Saves disk.

2. **Distributed** — PVC per node (for `localPathProvisioner` and similar).
   The operator ensures artifacts are present on every node where they
   are needed, pulling from Zot.

The choice is driven by `storageClassName` — if the backend supports ROX,
Shared mode is used; otherwise Distributed.

### 4.6 `backup/` — Backups of All Kinds

```
backup/
├── api/v1alpha1/       # BackupSchedule / ServerBackup / WorldBackup + Spec/Status
├── domain/             # BackupSchedule / ServerBackup / WorldBackup (records)
└── application/
    ├── BackupScheduleReconciler
    ├── ServerBackupReconciler
    └── WorldBackupReconciler
```

`BackupSchedule` is a cron-like CRD that triggers creation of concrete
Backup objects on schedule.

Backup destinations are defined in `STORAGE_ARCHITECTURE.md` — world
backups go to Garage (S3) via Longhorn's native backup target.

### 4.7 Per-Server Configuration Files

Handled by `server/ServerConfig` + `server/ServerData` (and the proxy /
plugin / mod / resource-pack analogues). `ServerConfig` owns
declarative file content (the `server.properties`, `paper-global.yml`,
plugin configs); `ServerData` owns runtime state paths and retention.
Both reference their owning workload via `spec.serverRef` /
`spec.proxyRef`.

### 4.8 Databases — Out of Scope

KubeMC does **not** manage databases in any form: no `DatabaseBinding`
CRD, no `DatabaseBackup`, no connection-injection helpers. Plugins that
need a database reference an existing Secret the user provides; the
database itself is created and maintained outside the operator
(CloudNativePG, Percona, AWS RDS, external Postgres — whatever the user
runs).

This is deliberate: database management is a deep domain with mature
operators. Re-implementing even a thin adapter adds a surface we would
have to keep in sync with every upstream change. Cleaner to leave it
out.

### 4.9 `world/` — Minecraft Worlds

```
world/
├── api/v1alpha1/       # World / WorldSpec / WorldStatus
├── domain/             # World (record)
└── application/
    └── WorldReconciler
```

A world as a standalone CRD — can be reused across servers, versioned,
shared.

Live world data lives on Longhorn PVCs (see `STORAGE_ARCHITECTURE.md`).
World backups live in Garage via Longhorn's S3 backup target.

### 4.10 `config/` — Platform Configuration (OKD-style)

```
config/
├── api/v1alpha1/
│   ├── KubeMCConfig / KubeMCConfigSpec / KubeMCConfigStatus
│   ├── KubeMCConsole / KubeMCConsoleSpec / KubeMCConsoleStatus
│   └── RegistryRef / ObjectStoreRef / BlockStoreRef
├── domain/
│   ├── KubeMCConfig / KubeMCConsole (records)
│   └── RegistryRef / ObjectStoreRef / BlockStoreRef (domain-local value records)
└── application/
    ├── KubeMCConfigReconciler
    └── KubeMCConsoleReconciler
```

**API group:** `config.kubemc.io/v1alpha1` — mirrors OKD's
`config.openshift.io`.

**Grouping strategy (two-group):** KubeMC uses two API groups, not one
per bounded context:

- **`config.kubemc.io`** — cluster-scoped platform singletons
  (`KubeMCConfig`, `KubeMCConsole`).
- **`kubemc.io`** — everything else (Server, Proxy, Plugin, World,
  ArtifactStore, etc.).

This mirrors OKD's pattern: Red Hat clusters API groups by *scope and
capability* (`config.openshift.io`, `operator.openshift.io`,
`apps.openshift.io`, …), not by bounded context. A single flat group
would blur the platform/workload split; one group per BC would be nine
groups of ceremony. Two groups keep platform config separate from
workload CRDs with the minimum moving parts.

**Cluster-scoped singletons:**

- **`KubeMCConfig`** (`metadata.name: cluster`) — abstract backend
  references the operator reads to decide where artifacts, objects,
  block volumes, and databases live. The CRD holds capability-level
  kinds (`OCI`, `S3`, `storageClass`, `operator`), not vendor names —
  so swapping Zot → Harbor or Garage → MinIO does not change the CRD
  schema.
- **`KubeMCConsole`** (`metadata.name: cluster`) — configuration for
  the Console deployment (host, branding, later: auth/providers).
  Analogous to OKD's `Console` CR.

**Why cluster-scoped:** these are platform-wide settings, not per-tenant
config. One source of truth per cluster avoids drift.

**Why abstract refs, not vendor types:**
`STORAGE_ARCHITECTURE.md` lists Longhorn/Garage/Zot/Loki as today's
default implementations, but the operator must not hard-code them.
`KubeMCConfig` is the seam that lets the stack evolve without CRD
breakage.

---

## 5. How the Operator Interacts with the Storage Stack

The operator has clear integration points with each storage layer
described in `STORAGE_ARCHITECTURE.md`:

| Storage Component | Operator Interaction                                     |
|-------------------|----------------------------------------------------------|
| **Longhorn**      | Creates world PVCs; triggers RCON `save-off` + snapshot before backup |
| **Garage**        | Provisions buckets on init; reads/writes via S3 API for backups |
| **Zot**           | Pushes artifacts on `*Artifact` reconciliation; pulls via init containers |
| **Loki**          | Reads logs for Console UI via LogQL; no direct writes    |

**Artifact flow (plugin example):**

```
1. User creates PluginArtifact
      ↓
2. PluginArtifactReconciler downloads JAR from Modrinth
      ↓
3. Operator pushes JAR as OCI artifact to Zot (backed by Garage)
      ↓
4. User creates PluginBinding → server X uses plugin Y
      ↓
5. InstallPlanReconciler creates InstallPlan with Download + Symlink actions
      ↓
6. On server pod start: init container pulls from Zot into ArtifactStore PVC
      ↓
7. Init container creates symlink in /plugins/ to the JAR in the store
      ↓
8. Minecraft server starts, loads the plugin
```

**Backup flow (world example):**

```
1. BackupSchedule triggers WorldBackup creation on cron
      ↓
2. WorldBackupReconciler sends RCON `save-all` + `save-off` to the server
      ↓
3. Operator triggers Longhorn VolumeSnapshot
      ↓
4. Longhorn pushes snapshot to Garage (kubemc-backups bucket)
      ↓
5. Operator sends RCON `save-on` to resume writes
      ↓
6. WorldBackup status updated with backup location and timestamp
```

---

## 6. Naming Conventions

### Java classes
- **No `Minecraft` prefix** — we are already in the `server`/`proxy` package
- Class `Server` → CRD `kind: MinecraftServer` via annotations
- Class `Proxy` → CRD `kind: MinecraftProxy`

### Wire layer (`api/v1alpha1/`)
- Flat — `Server`, `ServerSpec`, `ServerStatus`, `ServerPhase` co-located.
  No `model/` sub-folder.
- Classes, not records: must extend `CustomResource<Spec,Status>` (records
  can't extend classes) and Jackson / JOSDK expect bean shape
  (no-arg ctor + setters).

### Domain layer (`domain/`)
- Pure aggregate (record) at the root: `Server`, `Proxy`, `ArtifactStore`, …
- Value objects alongside: `ServerLifecycle`, `DeploymentReadiness`.
- No `model/` sub-folder. No `io.fabric8.*` / `io.javaoperatorsdk.*`
  imports — ArchUnit enforces.
- Domain never re-uses wire POJOs from `api/v1alpha1/`: when a wire
  type like `RegistryRef` has a domain meaning, it gets a parallel
  domain-local record (see `config/`).

### Enums
- Enum in `api/v1alpha1/` when it's part of the wire contract
  (`ServerPhase`, `InstallActionType`, `StoreType`).
- Enum in `domain/` when it represents a pure domain state
  (`ServerLifecycle`).

---

## 7. Key Design Decisions and Why

**Why bounded contexts instead of grouping by CRD type (catalogs/, artifacts/...):**
Flat grouping doesn't reflect relationships. `PluginCatalog` +
`PluginArtifact` + `PluginBinding` form one logical block and should
live together.

**Why InstallPlan is needed:**
Without it, it's unclear what the operator is actually doing. With
InstallPlan you get an audit trail, manual approval option, and user
visibility.

**Why Catalog is not split into Server/Proxy for plugins:**
The source is the same (Modrinth, Hangar). Target is determined at the
artifact level.

**Why Core IS split into Server/Proxy:**
Architecturally symmetric, but sources and compatibility rules differ.

**Why ArtifactStore, not ArtifactStorage:**
Store = instance/entity. Storage = concept/abstraction. CRDs use
instance semantics. Consistent with Kubernetes naming (PersistentVolume,
CatalogSource — not Storage).

**Why all Reconcilers live in a single operator:**
Simpler deployment, single configuration point. Separation is enforced
at the controller level inside the process (like OLM Operator vs Catalog
Operator).

**Why Lifecycle Managers are not Java classes:**
They are architectural groupings, not code. Physical expression is via
sub-packages under `application/`. Creating a class per Manager would
be a hollow wrapper with no behavior.

---

## 8. MVP Scope — Where to Start

Implementing all 9 contexts at once is not feasible. The minimal
value loop:

1. **`server/Server`** — basic Minecraft server launch via CRD
2. **`artifact/servercore/ServerCoreCatalog` + `ServerCoreArtifact`** —
   declarative management of Paper/Purpur/Fabric
3. **`storage/ArtifactStore`** — where downloaded jars go
4. **`artifact/plugin/PluginCatalog` + `PluginArtifact` + `PluginBinding`** —
   plugins mounted via symlink

After that:
- ProxyCore + Proxy
- ServerNetwork
- Mods
- ResourcePacks
- Backup, Config, Database, World — in any order, based on need

---

## 9. References

Where ideas came from:

- **OLM (Operator Lifecycle Manager)** — the core model of Catalog →
  Artifact → Binding → InstallPlan. We do the same thing, but for
  Minecraft artifacts instead of Kubernetes operators.
- **Pterodactyl** — UX reference for game server management
  (but it is not Kubernetes-native).
- **CloudNativePG** — cited only as an example of a mature operator in
  a domain (databases) KubeMC deliberately stays out of.
- **lexfrei/minecraft-operator** — the closest existing Kubernetes
  operator for Paper; worth borrowing its compatibility solver concept.

Companion documents:

- **`STORAGE_ARCHITECTURE.md`** — storage stack (Longhorn, Garage,
  Zot, Loki) and why each component was chosen.

---

## 10. What Makes KubeMC Unique

At the time of this project's inception, there is no full-fledged
solution that:

- Supports **Proxy + Server** as a unified system
- Is **Kubernetes-native with scaling**
- Manages the **full lifecycle of plugins/mods/cores**
- Provides a **proper UI** on top of all of that

Existing alternatives are either not Kubernetes-based (Pterodactyl),
limited to a single core type (lexfrei for Paper), or a patchwork
built on top of `itzg/docker-minecraft-server`.

KubeMC fills this gap with a cohesive declarative approach.

---

## 11. CRD Watch Model

The operator does not implement custom watches. Every `Reconciler<T>`
registered with the Quarkus Operator SDK (JOSDK under the hood) gets a
dedicated `SharedIndexInformer` for its CRD type. Dependent resources
declared via `@KubernetesDependent` / `@Dependent` register their own
informers — one per GVK, shared across reconcilers.

**Deployment model:**

- One operator process. All Lifecycle Managers and all informers live
  in the same pod.
- **Leader election** is enabled in production
  (`quarkus.operator-sdk.leader-election.enabled=true`) so multi-replica
  deployments elect a single active leader per CRD.
- Reconcilers are idempotent — on leader failover, the new leader
  re-reconciles every CR it owns.

**Why not a watch per operator process (OLM-style split):**
The code already enforces isolation at the package level via ArchUnit
(`bounded_contexts_are_isolated`). Splitting into multiple processes
would add deploy complexity without a matching gain — one process keeps
configuration, logging, and RBAC simple.

---

## 12. Distribution

The operator ships as a **Helm chart packaged as an OCI artifact**.

- Chart contents: operator `Deployment`, `ServiceAccount` + `ClusterRole`
  + `ClusterRoleBinding`, generated CRDs, a sample `KubeMCConfig`, a
  sample `KubeMCConsole`.
- Publish: `helm push oci://<registry>/kubemc kubemc-operator-<ver>.tgz`.
- Install: `helm install kubemc oci://<registry>/kubemc/kubemc-operator`.

**Why OCI-packaged Helm, not a tarball release asset:**

- The cluster's image registry already exists — we reuse it rather than
  adding a second artifact channel.
- Helm 3.8+ treats `oci://` as a first-class chart source; signing,
  provenance, and garbage collection all come from the registry.
- Matches how the Console and the operator's own image are distributed.

CRDs are shipped inside the chart rather than as a separate bundle —
the operator won't start without them, so pairing them keeps upgrades
atomic.
