package io.kubemc.artifact.domain.plugin;

import java.util.List;

public record PluginData(String bindingRef, List<String> trackedPaths, int intervalSeconds, int retentionDays) {
}
