package io.kubemc.config.domain;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.config.domain.model.ConfigFileSpec;
import io.kubemc.config.domain.model.ConfigFileStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class ConfigFile extends CustomResource<ConfigFileSpec, ConfigFileStatus>
        implements Namespaced {
}
