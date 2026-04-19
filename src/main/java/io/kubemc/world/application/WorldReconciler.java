package io.kubemc.world.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.world.api.v1alpha1.World;

@ControllerConfiguration
public class WorldReconciler implements Reconciler<World> {

    @Override
    public UpdateControl<World> reconcile(World resource, Context<World> context) {
        return UpdateControl.noUpdate();
    }
}
