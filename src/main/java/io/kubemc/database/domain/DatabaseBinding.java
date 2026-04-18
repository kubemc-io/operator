package io.kubemc.database.domain;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.database.domain.model.DatabaseBindingSpec;
import io.kubemc.database.domain.model.DatabaseBindingStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class DatabaseBinding extends CustomResource<DatabaseBindingSpec, DatabaseBindingStatus>
        implements Namespaced {
}
