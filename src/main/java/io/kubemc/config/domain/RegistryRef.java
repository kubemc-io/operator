package io.kubemc.config.domain;

public record RegistryRef(String kind, String endpoint, String pullSecretRef) {
}
