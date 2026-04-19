package io.kubemc.proxy.domain;

import java.util.Map;

public record ProxyConfig(String proxyRef, Map<String, String> files) {
}
