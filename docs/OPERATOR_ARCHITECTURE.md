# KubeMC Operator — Architecture

This document describes the architecture of the KubeMC operator: bounded
contexts, CRDs, code organization principles, and key design decisions.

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
in responsibility. Databases are out of scope: KubeMC does not manage
them and does not wrap them; operators exist for that (CloudNativePG,
Percona, etc.).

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
│   ├── plugin/        # PluginArtifact / PluginCatalog / PluginBinding / PluginConfig / PluginData + Spec/Status
│   ├── mod/           # ModArtifact / ModCatalog / ModBinding / ModConfig / ModData + Spec/Status
│   ├── resourcepack/  # ResourcePackArtifact / ResourcePackCatalog / ResourcePackBinding / ResourcePackConfig + Spec/Status
│   └── installplan/   # InstallPlan + InstallAction / InstallActionType / InstallPhase / Spec / Status
├── domain/            # pure records per sub-package (no Fabric8 / JOSDK imports)
│   ├── servercore/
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
    │   ├── PluginBindingReconciler
    │   ├── PluginConfigReconciler
    │   └── PluginDataReconciler
    ├── mod/
    │   ├── ModCatalogReconciler
    │   ├── ModArtifactReconciler
    │   ├── ModBindingReconciler
    │   ├── ModConfigReconciler
    │   └── ModDataReconciler
    ├── resourcepack/
    │   ├── ResourcePackCatalogReconciler
    │   ├── ResourcePackArtifactReconciler
    │   ├── ResourcePackBindingReconciler
    │   └── ResourcePackConfigReconciler
    ├── installplan/
    │   └── InstallPlanReconciler
    └── service/
        ├── ArtifactResolverService
        └── InstallPlanService
```

**Config/Data linkage:** `PluginConfig`/`PluginData` (and the mod/resource-pack
analogues) reference their workload via `spec.bindingRef` → `PluginBinding`.
PluginBinding remains the single composition point of (artifact, workload);
Config and Data inherit that composition by reference rather than carrying
their own `artifactRef` + `serverRef`. See §4.9 for the full pattern.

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

The class is named `Server`; its CRD kind is the fabric8 default (`Server`,
under group `kubemc.io`). `ServerConfig` and `ServerData`, by contrast,
carry an explicit `@Kind` because the desired kind diverges from the
class name: `kind: MinecraftServerConfig` and `kind: MinecraftServerData`
respectively. See §5 for the full `@Kind` rule.

`ServerPlugin`, `ServerMod`, and `ServerResourcePack` here are
**server-specific wrappers** (connections between a server and its
artifacts). Effectively they reference the corresponding `*Binding`
objects in `artifact/`.

`ServerConfig` owns the human-authored files that drive the server's
behavior: `server.properties`, `paper-global.yml`,
`paper-world-defaults.yml`, `bukkit.yml`, `spigot.yml`, `commands.yml`,
and — by default — a shipped `log4j2.xml` that strips the file appender
so logs flow only through stdout (and therefore into Loki, per
`STORAGE_ARCHITECTURE.md` §3.4). Sources are `inline` or `configMap` at
MVP; `git` and `jarDefault` come later.

`ServerData` owns runtime administrative state on a **whitelist**: only
explicitly listed files are backed up, so new Minecraft releases and
third-party plugins cannot leak state into the backup. The default
whitelist is `ops.json`, `whitelist.json`, `banned-players.json`,
`banned-ips.json`, `usercache.json`. Backup strategy for MVP is
`periodic` with a configurable interval and retention. Explicit
exclusions (each has its own home): worlds → `World` / `WorldBackup`,
plugin state → `PluginData`, plugin-internal logs → out of scope
entirely.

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

No `Mod` — proxies don't support mods, they only work with
Bukkit/Velocity plugin APIs.

`ProxyConfig` and `ProxyData` are the proxy-side analogues of
`ServerConfig` and `ServerData`. `ProxyConfig` covers the human-edited
files (e.g. `velocity.toml`, `config.yml` for BungeeCord) with the same
source set as `ServerConfig`. `ProxyData` tracks proxy-level admin state
with the same whitelist discipline. Kinds (via `@Kind`):
`MinecraftProxyConfig`, `MinecraftProxyData`. The `Proxy` aggregate
itself uses the fabric8 default kind (`Proxy`).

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

Physical storage of downloaded artifacts on the cluster.

```
storage/
├── api/v1alpha1/
│   ├── ArtifactStore / ArtifactStoreSpec / ArtifactStoreStatus
│   ├── StoreType       # enum: Shared | Distributed
│   ├── StoreVolume     # per-node volume info
│   └── StorageBackend  # NFS | CephFS | LocalPath
├── domain/             # ArtifactStore (record)
└── application/
    └── ArtifactStoreReconciler
```

**Two operating modes:**

1. **Shared** — single PVC with `ReadOnlyMany` access mode (CephFS, NFS).
   All servers mount it and create symlinks to the jars they need. Saves disk.

2. **Distributed** — PVC per node (for `localPathProvisioner` and similar).
   The controller ensures artifacts are present on every node where they
   are needed.

The choice is driven by `storageClassName` — if the backend supports ROX,
Shared mode is used; otherwise Distributed.

**Multiple Stores** — you can create separate ones for different purposes
(modded servers separately, staging separately). `Artifact.spec.storeRef`
indicates which Store an artifact goes into.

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
Backup objects on schedule. Database backups are deliberately absent —
databases are out of scope for KubeMC; defer to the managing database
operator (CloudNativePG etc.) for that concern.

`ServerData` (§4.2) is a separate, independently-scheduled construct
covering server-level admin state; it lives in `server/`, not here.

### 4.7 `config/` — Cluster Platform Singletons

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

`config/` holds **cluster-scoped** platform singletons, analogous to
`config.openshift.io` in OKD. CRDs here live under the
`config.kubemc.io` API group (everything else is `kubemc.io`).

- **`KubeMCConfig`** — the cluster singleton (convention
  `metadata.name: cluster`) with abstract backend references:
  `registry` (OCI; default Zot), `objectStore` (S3; default Garage),
  `blockStore` (StorageClass; default Longhorn), `logs` (Loki, later).
  Vendors are swappable without touching the CRD surface.
- **`KubeMCConsole`** — the console deployment contract (image, route,
  OIDC settings).

**Per-resource configuration does not live here.** `server.properties`,
plugin `config.yml`, and similar human-authored files are owned by the
resource's own BC via the Config/Data pattern — see §4.9.

### 4.8 `world/` — Minecraft Worlds

```
world/
├── api/v1alpha1/       # World / WorldSpec / WorldStatus
├── domain/             # World (record)
└── application/
    └── WorldReconciler
```

A world as a standalone CRD — can be reused across servers, versioned,
shared.

### 4.9 Config/Data Separation Pattern

Every stateful resource in KubeMC is modeled as **three orthogonal planes**:

- **Artifact** — the binary (JAR, core). Source of truth: Zot / OCI registry.
- **Config** — human-authored declarative configuration. Source of truth:
  Git (or inline / ConfigMap as fallback).
- **Data** — machine-written runtime state. Source of truth: Garage / S3
  via a strategy appropriate to the file type.

This mirrors the classic config plane / data plane split: humans edit
Config, machines write Data, and binaries live next to neither. Each plane
has its own change cadence, review process, backup strategy, and
retention policy — so bundling them into a single CRD would couple three
unrelated lifecycles.

#### Resource matrix

| Resource      | Artifact                      | Config                  | Data                  | BC                         |
|---------------|-------------------------------|-------------------------|-----------------------|----------------------------|
| Server        | `MinecraftServerCoreArtifact` | `MinecraftServerConfig` | `MinecraftServerData` | `server/`                  |
| Proxy         | `MinecraftProxyCoreArtifact`  | `MinecraftProxyConfig`  | `MinecraftProxyData`  | `proxy/`                   |
| Plugin        | `PluginArtifact`              | `PluginConfig`          | `PluginData`          | `artifact/plugin/`         |
| Mod           | `ModArtifact`                 | `ModConfig`             | `ModData`             | `artifact/mod/`            |
| Resource Pack | `ResourcePackArtifact`        | `ResourcePackConfig`    | —                     | `artifact/resourcepack/`   |

Resource packs have no runtime state, so no Data CRD.

#### Linkage

- **Server / Proxy** Config and Data reference the workload directly via
  `spec.serverRef` / `spec.proxyRef`.
- **Plugin / Mod / ResourcePack** Config and Data reference a `*Binding`
  via `spec.bindingRef`. `PluginBinding` (and siblings) remain the single
  composition point of `(artifact, workload)`; Config and Data inherit
  that composition by reference rather than carrying their own
  `artifactRef` + `workloadRef`. One ref per CRD keeps the graph DRY and
  prevents drift between duplicate pairs.

#### Config sources (sealed)

- `inline` — content embedded in the spec. **MVP.**
- `configMap` — reference an existing ConfigMap/Secret. **MVP.**
- `git` — repo + path + ref, synced by the reconciler. *v1.5.*
- `jarDefault` — extract defaults from the artifact JAR and bootstrap
  them into Git. *v2.*

#### Data strategies (sealed)

- `periodic` — copy every N minutes. Fits small JSON (ops/whitelist/bans).
  **MVP.**
- `litestream` — streaming replication for SQLite. *v1.5.*
- `onChange` — inotify-driven. *v2.*

#### Ownership boundary

KubeMC owns spec, deployment, health, runtime logs, and
security-critical admin state (ops / whitelist / bans). KubeMC does
**not** own plugin-internal concerns: custom SQLite schemas, debug
files written directly via `FileWriter`, plugin-specific log formats.
This boundary is what keeps the project from devolving into a per-plugin
adapter catalog.

#### Logging

The default `log4j2.xml` shipped by `MinecraftServerConfig` removes the
file appender; all logs flow through stdout and are captured by Loki
(see `STORAGE_ARCHITECTURE.md` §3.4). Plugin-internal file logs
(`/plugins/<name>/logs/*.log`) are explicitly out of scope — users
configure size/retention through the plugin's own `config.yml`.

#### MVP callout

For the MVP, only Server gets Config and Data: `inline` + `configMap`
sources on `MinecraftServerConfig`; `periodic` strategy on
`MinecraftServerData` with a 30-day retention. Plugin / Mod /
ResourcePack Config and Data ship alongside the Plugin Lifecycle
Manager work (§7).

---

## 5. Naming Conventions

### Java classes
- **No `Minecraft` prefix on class names** — we are already in the
  `server`/`proxy` package. Classes stay short: `Server`, `Proxy`,
  `ServerConfig`, `ProxyData`, `PluginConfig`, etc.

### `@Kind` rule
- `@Kind` is used **only when the desired kind on the wire differs from
  the simple class name**. Otherwise the fabric8 default (class name)
  applies.
- Classes that carry `@Kind` today:
  - `ServerConfig` → `kind: MinecraftServerConfig`
  - `ServerData` → `kind: MinecraftServerData`
  - `ProxyConfig` → `kind: MinecraftProxyConfig`
  - `ProxyData` → `kind: MinecraftProxyData`
- Classes that do **not** carry `@Kind` (kind defaults to the class name):
  - `Server`, `Proxy` — revisit later if disambiguation is needed
  - `ServerPlugin`, `ServerMod`, `ServerResourcePack`, `ProxyPlugin`
  - Plugin / Mod / ResourcePack Config and Data — "Plugin" and "Mod"
    are already unambiguous in the `kubemc.io` group and don't collide
    with vanilla Minecraft vocabulary.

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

## 6. Key Design Decisions and Why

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

**Why Config and Data are split out from the Artifact:**
Config is human-authored and belongs in Git (diffable, reviewable,
revertable via `git checkout`). Data is machine-written and belongs in
S3 via periodic snapshots or Litestream. The artifact itself is an
immutable binary in an OCI registry. Three change cadences, three
review models, three retention policies — bundling them into one CRD
would couple lifecycles that have nothing in common.

**Why `bindingRef` instead of direct dual refs on plugin Config/Data:**
`PluginBinding` (and siblings) already compose `(artifact, workload)`.
If `PluginConfig` carried its own `artifactRef` + `serverRef`, the same
pair would exist twice and could drift. One ref through the binding
keeps the graph DRY and makes the binding the single point of truth
for "plugin X is installed on server Y".

---

## 7. MVP Scope — Where to Start

Implementing all 8 contexts at once is not feasible. The minimal
value loop:

1. **`server/Server`** — basic Minecraft server launch via CRD
2. **`artifact/core/ServerCoreCatalog` + `ServerCoreArtifact`** —
   declarative management of Paper/Purpur/Fabric
3. **`storage/ArtifactStore`** — where downloaded jars go
4. **`artifact/plugin/PluginCatalog` + `PluginArtifact` + `PluginBinding`** —
   plugins mounted via symlink
5. **`server/ServerConfig`** — `inline` + `configMap` sources;
   ships the default stdout-only `log4j2.xml`.
6. **`server/ServerData`** — whitelist of the five admin JSON files
   (`ops`, `whitelist`, `banned-players`, `banned-ips`, `usercache`)
   with a `periodic` backup strategy and 30-day retention.

After that:
- ProxyCore + Proxy (with `ProxyConfig` + `ProxyData`)
- ServerNetwork
- Mods (with `ModConfig` + `ModData`)
- ResourcePacks (with `ResourcePackConfig`)
- `PluginConfig` + `PluginData`
- Backup, World — in any order, based on need
- Git source for `*Config` (v1.5); Litestream for `PluginData` (v1.5)

---

## 8. References

Where ideas came from:

- **OLM (Operator Lifecycle Manager)** — the core model of Catalog →
  Artifact → Binding → InstallPlan. We do the same thing, but for
  Minecraft artifacts instead of Kubernetes operators.
- **Pterodactyl** — UX reference for game server management
  (but it is not Kubernetes-native).
- **lexfrei/minecraft-operator** — the closest existing Kubernetes
  operator for Paper; worth borrowing its compatibility solver concept.

---

## 9. What Makes KubeMC Unique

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