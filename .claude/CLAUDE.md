# KubeMC Operator

## About KubeMC
KubeMC is a project that is set as a target to make minecraft server k8s-native.

## About KubeMC Operator

KubeMC Operator is a part of KubeMC project.
Which is a kubernetes operator.
Which should be used to operate with k8s CRDs of kubemc.io

## Stack

- Java
- Quarkus
- Operator SDK for kubernetes

## Architecture

- DDD

## Structure should be like

Each bounded context has three layers:

entity/api/v1alpha1  — Fabric8 CRD envelope + Spec/Status/enums (wire contract to etcd; classes, not records)
entity/domain        — pure aggregates (records) and value objects; no Fabric8 / JOSDK imports (ArchUnit enforces)
entity/application   — Reconcilers, mappers (toDomain / applyStatus), dependent resources

for example:

server/api/v1alpha1
server/domain
server/application

See `docs/OPERATOR_ARCHITECTURE.md` §3 and §6 for the full contract.

## Documentation

All architecture docs live in `docs/`:

- `docs/OPERATOR_ARCHITECTURE.md` — operator bounded contexts and CRDs
- `docs/STORAGE_ARCHITECTURE.md` — storage stack (Longhorn, Garage, Zot, Loki)
- `docs/CONSOLE_FRONTEND_ARCHITECTURE.md` — Console frontend (Nuxt + FSD)
- `docs/AUTH_ARCHITECTURE.md` — auth stack (Dex + Kubernetes RBAC)

## Dev Tooling

See `.claude/TOOLING.md` for the formatter, import sorter, compile gate,
and pre-commit hook. Run `./mvnw initialize` once after cloning to
install the hook.

