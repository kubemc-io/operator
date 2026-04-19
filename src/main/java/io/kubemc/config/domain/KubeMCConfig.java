package io.kubemc.config.domain;

import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.config.domain.model.KubeMCConfigSpec;
import io.kubemc.config.domain.model.KubeMCConfigStatus;

@Group("config.kubemc.io")
@Version("v1alpha1")
public class KubeMCConfig extends CustomResource<KubeMCConfigSpec, KubeMCConfigStatus> {
}
