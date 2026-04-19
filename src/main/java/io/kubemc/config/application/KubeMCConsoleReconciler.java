package io.kubemc.config.application;

import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.kubemc.config.api.v1alpha1.KubeMCConsole;
import io.kubemc.config.api.v1alpha1.KubeMCConsoleStatus;

@ControllerConfiguration
public class KubeMCConsoleReconciler implements Reconciler<KubeMCConsole> {

    @Override
    public UpdateControl<KubeMCConsole> reconcile(KubeMCConsole resource, Context<KubeMCConsole> context) {
        if (resource.getStatus() == null) {
            resource.setStatus(new KubeMCConsoleStatus());
        }
        resource.getStatus().setPhase("Pending");
        return UpdateControl.patchStatus(resource);
    }
}
