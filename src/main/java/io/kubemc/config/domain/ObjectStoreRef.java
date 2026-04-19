package io.kubemc.config.domain;

public record ObjectStoreRef(String kind, String endpoint, String bucket, String credentialsRef) {
}
