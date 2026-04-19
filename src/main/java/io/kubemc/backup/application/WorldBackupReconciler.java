package io.kubemc.backup.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.backup.api.v1alpha1.WorldBackup;

@ControllerConfiguration
public class WorldBackupReconciler implements Reconciler<WorldBackup> {

    @Override
    public UpdateControl<WorldBackup> reconcile(
            WorldBackup resource, Context<WorldBackup> context) {
        return UpdateControl.noUpdate();
    }
}
