package io.kubemc.server.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.server.domain.ServerMod;

@ControllerConfiguration
public class ServerModReconciler implements Reconciler<ServerMod> {

    @Override
    public UpdateControl<ServerMod> reconcile(ServerMod resource, Context<ServerMod> context) {
        return UpdateControl.noUpdate();
    }
}