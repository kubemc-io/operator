package io.kubemc.proxy.domain;

import java.util.List;

public record ProxyData(String proxyRef, List<String> trackedPaths, int intervalSeconds, int retentionDays) {
}
