package io.kubemc.backup.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.backup.domain.DatabaseBackup;

@ControllerConfiguration
public class DatabaseBackupReconciler implements Reconciler<DatabaseBackup> {

    @Override
    public UpdateControl<DatabaseBackup> reconcile(
            DatabaseBackup resource, Context<DatabaseBackup> context) {
        return UpdateControl.noUpdate();
    }
}
