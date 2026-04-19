package io.kubemc.config.domain;

public record KubeMCConfig(RegistryRef registry, ObjectStoreRef objectStore, BlockStoreRef blockStore) {
}
