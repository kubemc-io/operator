package io.kubemc.backup.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.backup.api.v1alpha1.ServerBackup;

@ControllerConfiguration
public class ServerBackupReconciler implements Reconciler<ServerBackup> {

    @Override
    public UpdateControl<ServerBackup> reconcile(
            ServerBackup resource, Context<ServerBackup> context) {
        return UpdateControl.noUpdate();
    }
}
