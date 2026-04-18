package io.kubemc.world.domain;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.world.domain.model.WorldSpec;
import io.kubemc.world.domain.model.WorldStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class World extends CustomResource<WorldSpec, WorldStatus>
        implements Namespaced {
}
