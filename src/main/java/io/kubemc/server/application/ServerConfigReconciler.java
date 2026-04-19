package io.kubemc.server.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.server.api.v1alpha1.ServerConfig;

@ControllerConfiguration
public class ServerConfigReconciler implements Reconciler<ServerConfig> {

    @Override
    public UpdateControl<ServerConfig> reconcile(ServerConfig resource, Context<ServerConfig> context) {
        return UpdateControl.noUpdate();
    }
}
