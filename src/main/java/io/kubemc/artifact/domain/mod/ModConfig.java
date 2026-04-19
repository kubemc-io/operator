package io.kubemc.artifact.domain.mod;

import java.util.Map;

public record ModConfig(String bindingRef, String mountPath, Map<String, String> files) {
}
