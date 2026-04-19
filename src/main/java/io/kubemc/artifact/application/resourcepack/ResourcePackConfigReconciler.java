package io.kubemc.artifact.application.resourcepack;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.artifact.domain.resourcepack.ResourcePackConfig;

@ControllerConfiguration
public class ResourcePackConfigReconciler implements Reconciler<ResourcePackConfig> {

    @Override
    public UpdateControl<ResourcePackConfig> reconcile(ResourcePackConfig resource, Context<ResourcePackConfig> context) {
        return UpdateControl.noUpdate();
    }
}
