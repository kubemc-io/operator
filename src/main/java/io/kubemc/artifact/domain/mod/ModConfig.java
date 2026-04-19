package io.kubemc.artifact.domain.mod;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.artifact.domain.mod.model.ModConfigSpec;
import io.kubemc.artifact.domain.mod.model.ModConfigStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class ModConfig extends CustomResource<ModConfigSpec, ModConfigStatus>
        implements Namespaced {
}
