package io.kubemc.config.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.config.api.v1alpha1.KubeMCConfig;
import io.kubemc.config.api.v1alpha1.KubeMCConfigStatus;

@ControllerConfiguration
public class KubeMCConfigReconciler implements Reconciler<KubeMCConfig> {

    @Override
    public UpdateControl<KubeMCConfig> reconcile(KubeMCConfig resource, Context<KubeMCConfig> context) {
        if (resource.getStatus() == null) {
            resource.setStatus(new KubeMCConfigStatus());
        }
        resource.getStatus().setPhase("Ready");
        return UpdateControl.patchStatus(resource);
    }
}
