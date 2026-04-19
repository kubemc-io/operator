package io.kubemc.server.domain;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Kind;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.server.domain.model.ServerConfigSpec;
import io.kubemc.server.domain.model.ServerConfigStatus;

@Group("kubemc.io")
@Version("v1alpha1")
@Kind("MinecraftServerConfig")
public class ServerConfig extends CustomResource<ServerConfigSpec, ServerConfigStatus>
        implements Namespaced {
}
