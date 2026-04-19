package io.kubemc.artifact.domain.plugin;

import java.util.Map;

public record PluginConfig(String bindingRef, String mountPath, Map<String, String> files) {
}
