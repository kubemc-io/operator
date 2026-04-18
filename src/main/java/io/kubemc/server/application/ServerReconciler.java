package io.kubemc.server.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.server.domain.Server;

@ControllerConfiguration
public class ServerReconciler implements Reconciler<Server> {

    @Override
    public UpdateControl<Server> reconcile(
            Server resource, Context<Server> context) {
        return UpdateControl.noUpdate();
    }
}
