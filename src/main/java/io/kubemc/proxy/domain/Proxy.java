package io.kubemc.proxy.domain;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.proxy.domain.model.ProxySpec;
import io.kubemc.proxy.domain.model.ProxyStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class Proxy extends CustomResource<ProxySpec, ProxyStatus>
        implements Namespaced {
}
