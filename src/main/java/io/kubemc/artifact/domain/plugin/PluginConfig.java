package io.kubemc.artifact.domain.plugin;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.artifact.domain.plugin.model.PluginConfigSpec;
import io.kubemc.artifact.domain.plugin.model.PluginConfigStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class PluginConfig extends CustomResource<PluginConfigSpec, PluginConfigStatus>
        implements Namespaced {
}
