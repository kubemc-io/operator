package io.kubemc.server.domain;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.server.domain.model.ServerResourcePackSpec;
import io.kubemc.server.domain.model.ServerResourcePackStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class ServerResourcePack extends CustomResource<ServerResourcePackSpec, ServerResourcePackStatus>
        implements Namespaced {
}