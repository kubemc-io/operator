package io.kubemc.server.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.server.api.v1alpha1.ServerData;

@ControllerConfiguration
public class ServerDataReconciler implements Reconciler<ServerData> {

    @Override
    public UpdateControl<ServerData> reconcile(ServerData resource, Context<ServerData> context) {
        return UpdateControl.noUpdate();
    }
}
