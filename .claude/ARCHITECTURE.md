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
Each context contains `application/` and `domain/`:

- **`domain/`** — aggregates (CRD entities) at the root
- **`domain/model/`** — Spec, Status, value objects, enums
- **`application/`** — Reconcilers and business services

```
io.kubemc
├── artifact       # Catalog + Artifact + Binding + InstallPlan
├── backup         # ServerBackup, WorldBackup, DatabaseBackup, Schedule
├── config         # ConfigFile
├── database       # DatabaseBinding
├── network        # ServerNetwork (routing proxy → servers)
├── proxy          # MinecraftProxy + ProxyPlugin
├── server         # MinecraftServer + Plugin + Mod + ResourcePack
├── storage        # ArtifactStore
└── world          # World
```

**Nine bounded contexts** — each self-contained with minimal overlap
in responsibility.

---

## 4. Bounded Contexts — In Detail

### 4.1 `artifact/` — Heart of the System

The most complex context. Manages the full lifecycle of all artifacts:
cores, plugins, mods, resource packs.

```
artifact/
├── application/
│   ├── core/
│   │   ├── ServerCoreCatalogReconciler
│   │   ├── ServerCoreArtifactReconciler
│   │   ├── ProxyCoreCatalogReconciler
│   │   └── ProxyCoreArtifactReconciler
│   ├── plugin/
│   │   ├── PluginCatalogReconciler
│   │   ├── PluginArtifactReconciler
│   │   └── PluginBindingReconciler
│   ├── mod/
│   │   ├── ModCatalogReconciler
│   │   ├── ModArtifactReconciler
│   │   └── ModBindingReconciler
│   ├── resourcepack/
│   │   ├── ResourcePackCatalogReconciler
│   │   ├── ResourcePackArtifactReconciler
│   │   └── ResourcePackBindingReconciler
│   ├── installplan/
│   │   └── InstallPlanReconciler
│   └── service/
│       ├── ArtifactResolverService
│       └── InstallPlanService
└── domain/
    ├── core/
    │   ├── ServerCoreArtifact / ServerCoreCatalog
    │   ├── ProxyCoreArtifact / ProxyCoreCatalog
    │   └── model/
    ├── plugin/
    │   ├── PluginArtifact / PluginCatalog / PluginBinding
    │   └── model/
    ├── mod/ ...
    ├── resourcepack/ ...
    └── installplan/
        ├── InstallPlan
        └── model/ (InstallAction, InstallActionType, InstallPhase, Spec, Status)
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
├── application/
│   ├── ServerReconciler
│   ├── PluginReconciler
│   ├── ModReconciler
│   └── ResourcePackReconciler
└── domain/
    ├── Server / Plugin / Mod / ResourcePack
    └── model/
```

The class is named `Server`, but it registers in Kubernetes as
`kind: MinecraftServer` via `@Group` / `@Kind` annotations. This matters:
class names stay concise (we are already in the `server` package), while
the kind in Kubernetes is explicit.

`Plugin`, `Mod`, and `ResourcePack` here are **server-specific wrappers**
(connections between a server and its artifacts). Effectively they
reference the corresponding `*Binding` objects in `artifact/`.

### 4.3 `proxy/` — Minecraft Proxy

Fully symmetric to `server/` but for Velocity / BungeeCord / Waterfall.

```
proxy/
├── application/
│   ├── ProxyReconciler
│   └── ProxyPluginReconciler
└── domain/
    ├── Proxy / ProxyPlugin
    └── model/
```

No `Mod` — proxies don't support mods, they only work with
Bukkit/Velocity plugin APIs.

### 4.4 `network/` — Proxy ↔ Servers Routing

```
network/
├── application/
│   └── ServerNetworkReconciler
└── domain/
    ├── ServerNetwork
    └── model/
        ├── BackendRef     # reference to a Server as a backend
        ├── ForcedHost     # hostname-based routing
        ├── RoutingRule
        ├── ServerNetworkSpec
        └── ServerNetworkStatus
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
├── application/
│   └── ArtifactStoreReconciler
└── domain/
    ├── ArtifactStore
    └── model/
        ├── ArtifactStoreSpec
        ├── ArtifactStoreStatus
        ├── StoreType       # enum: Shared | Distributed
        ├── StoreVolume     # per-node volume info
        └── StorageBackend  # NFS | CephFS | LocalPath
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
├── application/
│   ├── BackupScheduleReconciler
│   ├── ServerBackupReconciler
│   ├── WorldBackupReconciler
│   └── DatabaseBackupReconciler
└── domain/
    ├── BackupSchedule / ServerBackup / WorldBackup / DatabaseBackup
    └── model/
```

`BackupSchedule` is a cron-like CRD that triggers creation of concrete
Backup objects on schedule.

### 4.7 `config/` — Configuration Files

```
config/
├── application/
│   └── ConfigFileReconciler
└── domain/
    ├── ConfigFile
    └── model/
```

A thin wrapper around ConfigMap/Secret that declares "this set of files
mounts into this server at these paths". Allows declarative management of
`server.properties`, `paper-global.yml`, plugin configs, etc.

### 4.8 `database/` — Database Attachment

```
database/
├── application/
│   └── DatabaseBindingReconciler
└── domain/
    ├── DatabaseBinding
    └── model/
        ├── ConnectionInfo
        ├── DatabaseType    # enum: postgres | mysql | mariadb | sqlite
        ├── ExposureType    # enum: envVars | configFile
        ├── DatabaseBindingSpec
        └── DatabaseBindingStatus
```

**Key design decision: KubeMC does NOT manage databases itself.**

Database management is a huge domain (CloudNativePG, Percona Operator,
Vitess, etc.). Reinventing it makes no sense. Instead, `DatabaseBinding`
acts as an **adapter**:

- The user creates the database however they want (managed or external)
- The user creates a Secret with credentials
- `DatabaseBinding` points to where the database is and how to expose it
  to the plugin

This gives freedom of choice (AWS RDS, CNPG, Percona, external Postgres)
and keeps KubeMC from becoming yet another database operator.

### 4.9 `world/` — Minecraft Worlds

```
world/
├── application/
│   └── WorldReconciler
└── domain/
    ├── World
    └── model/
```

A world as a standalone CRD — can be reused across servers, versioned,
shared.

---

## 5. Naming Conventions

### Java classes
- **No `Minecraft` prefix** — we are already in the `server`/`proxy` package
- Class `Server` → CRD `kind: MinecraftServer` via annotations
- Class `Proxy` → CRD `kind: MinecraftProxy`

### Model inside an aggregate
- Aggregate (CRD entity) — at the root of `domain/`
- Spec, Status, value objects, enums — in `domain/model/`
- The same structure is used across ALL bounded contexts

### Enums
- Separate files inside `model/`
- Examples: `ServerPhase`, `InstallActionType`, `StoreType`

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

**Why DatabaseBinding, not Database:**
KubeMC does not manage databases. `Binding` more accurately reflects the
role — it's an **attachment** of an existing database to a workload.

**Why all Reconcilers live in a single operator:**
Simpler deployment, single configuration point. Separation is enforced
at the controller level inside the process (like OLM Operator vs Catalog
Operator).

---

## 7. MVP Scope — Where to Start

Implementing all 9 contexts at once is not feasible. The minimal
value loop:

1. **`server/Server`** — basic Minecraft server launch via CRD
2. **`artifact/core/ServerCoreCatalog` + `ServerCoreArtifact`** —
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

## 8. References

Where ideas came from:

- **OLM (Operator Lifecycle Manager)** — the core model of Catalog →
  Artifact → Binding → InstallPlan. We do the same thing, but for
  Minecraft artifacts instead of Kubernetes operators.
- **Pterodactyl** — UX reference for game server management
  (but it is not Kubernetes-native).
- **CloudNativePG** — how a proper "smart" database operator is built,
  and why we deliberately do NOT reinvent it.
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