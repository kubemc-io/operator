package io.kubemc.proxy.api.v1alpha1;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Kind;
import io.fabric8.kubernetes.model.annotation.Version;

@Group("kubemc.io")
@Version("v1alpha1")
@Kind("MinecraftProxyConfig")
public class ProxyConfig extends CustomResource<ProxyConfigSpec, ProxyConfigStatus>
        implements Namespaced {
}
