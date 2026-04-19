package io.kubemc.artifact.domain.plugin;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.artifact.domain.plugin.model.PluginDataSpec;
import io.kubemc.artifact.domain.plugin.model.PluginDataStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class PluginData extends CustomResource<PluginDataSpec, PluginDataStatus>
        implements Namespaced {
}
