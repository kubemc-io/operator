package io.kubemc.artifact.api.v1alpha1.resourcepack;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;

@Group("kubemc.io")
@Version("v1alpha1")
public class ResourcePackConfig extends CustomResource<ResourcePackConfigSpec, ResourcePackConfigStatus>
        implements Namespaced {
}
