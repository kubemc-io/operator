package io.kubemc.artifact.domain.resourcepack;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.artifact.domain.resourcepack.model.ResourcePackConfigSpec;
import io.kubemc.artifact.domain.resourcepack.model.ResourcePackConfigStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class ResourcePackConfig extends CustomResource<ResourcePackConfigSpec, ResourcePackConfigStatus>
        implements Namespaced {
}
