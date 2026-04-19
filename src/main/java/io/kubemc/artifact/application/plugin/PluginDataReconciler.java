package io.kubemc.artifact.application.plugin;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.artifact.api.v1alpha1.plugin.PluginData;

@ControllerConfiguration
public class PluginDataReconciler implements Reconciler<PluginData> {

    @Override
    public UpdateControl<PluginData> reconcile(PluginData resource, Context<PluginData> context) {
        return UpdateControl.noUpdate();
    }
}
