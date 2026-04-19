package io.kubemc.server.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.server.api.v1alpha1.ServerResourcePack;

@ControllerConfiguration
public class ServerResourcePackReconciler implements Reconciler<ServerResourcePack> {

    @Override
    public UpdateControl<ServerResourcePack> reconcile(ServerResourcePack resource, Context<ServerResourcePack> context) {
        return UpdateControl.noUpdate();
    }
}