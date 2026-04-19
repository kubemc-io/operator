package io.kubemc.artifact.domain.mod;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.artifact.domain.mod.model.ModDataSpec;
import io.kubemc.artifact.domain.mod.model.ModDataStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class ModData extends CustomResource<ModDataSpec, ModDataStatus>
        implements Namespaced {
}
