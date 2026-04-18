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

entity/domain
entity/application

for example:

server/domain
server/application

## Dev Tooling

See `.claude/TOOLING.md` for the formatter, import sorter, compile gate,
and pre-commit hook. Run `./mvnw initialize` once after cloning to
install the hook.

