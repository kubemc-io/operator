package io.kubemc.backup.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.backup.api.v1alpha1.BackupSchedule;

@ControllerConfiguration
public class BackupScheduleReconciler implements Reconciler<BackupSchedule> {

    @Override
    public UpdateControl<BackupSchedule> reconcile(
            BackupSchedule resource, Context<BackupSchedule> context) {
        return UpdateControl.noUpdate();
    }
}
