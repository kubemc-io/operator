package io.kubemc.artifact.application.mod;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.artifact.api.v1alpha1.mod.ModConfig;

@ControllerConfiguration
public class ModConfigReconciler implements Reconciler<ModConfig> {

    @Override
    public UpdateControl<ModConfig> reconcile(ModConfig resource, Context<ModConfig> context) {
        return UpdateControl.noUpdate();
    }
}
