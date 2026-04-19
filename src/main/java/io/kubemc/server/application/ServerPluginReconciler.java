package io.kubemc.server.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.server.api.v1alpha1.ServerPlugin;

@ControllerConfiguration
public class ServerPluginReconciler implements Reconciler<ServerPlugin> {

    @Override
    public UpdateControl<ServerPlugin> reconcile(ServerPlugin resource, Context<ServerPlugin> context) {
        return UpdateControl.noUpdate();
    }
}