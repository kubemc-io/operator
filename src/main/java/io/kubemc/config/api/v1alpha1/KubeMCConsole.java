package io.kubemc.config.api.v1alpha1;

import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;

@Group("config.kubemc.io")
@Version("v1alpha1")
public class KubeMCConsole extends CustomResource<KubeMCConsoleSpec, KubeMCConsoleStatus> {
}
