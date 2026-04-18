package io.kubemc.backup.domain;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.Version;
import io.kubemc.backup.domain.model.DatabaseBackupSpec;
import io.kubemc.backup.domain.model.DatabaseBackupStatus;

@Group("kubemc.io")
@Version("v1alpha1")
public class DatabaseBackup extends CustomResource<DatabaseBackupSpec, DatabaseBackupStatus>
        implements Namespaced {
}
