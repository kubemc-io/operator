package io.kubemc.artifact.domain.resourcepack;

import java.util.Map;

public record ResourcePackConfig(String bindingRef, Map<String, String> files) {
}
