package io.kubemc.artifact.domain.mod;

import java.util.List;

public record ModData(String bindingRef, List<String> trackedPaths, int intervalSeconds, int retentionDays) {
}
