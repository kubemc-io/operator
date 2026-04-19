package io.kubemc.proxy.domain;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Kind;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.proxy.domain.model.ProxyDataSpec;
import io.kubemc.proxy.domain.model.ProxyDataStatus;

@Group("kubemc.io")
@Version("v1alpha1")
@Kind("MinecraftProxyData")
public class ProxyData extends CustomResource<ProxyDataSpec, ProxyDataStatus>
        implements Namespaced {
}
