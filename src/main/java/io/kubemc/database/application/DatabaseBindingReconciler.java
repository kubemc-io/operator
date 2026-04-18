package io.kubemc.database.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.database.domain.DatabaseBinding;

@ControllerConfiguration
public class DatabaseBindingReconciler implements Reconciler<DatabaseBinding> {

    @Override
    public UpdateControl<DatabaseBinding> reconcile(DatabaseBinding resource, Context<DatabaseBinding> context) {
        return UpdateControl.noUpdate();
    }
}
