package io.kubemc.artifact.application.plugin;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.artifact.api.v1alpha1.plugin.PluginConfig;

@ControllerConfiguration
public class PluginConfigReconciler implements Reconciler<PluginConfig> {

    @Override
    public UpdateControl<PluginConfig> reconcile(PluginConfig resource, Context<PluginConfig> context) {
        return UpdateControl.noUpdate();
    }
}
