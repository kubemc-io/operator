package io.kubemc.server.application;

import io.fabric8.kubernetes.api.model.apps.Deployment;
import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.javaoperatorsdk.operator.api.reconciler.Workflow;
import io.javaoperatorsdk.operator.api.reconciler.dependent.Dependent;
import io.kubemc.server.domain.Server;
import io.kubemc.server.domain.model.ServerStatus;

@ControllerConfiguration
@Workflow(dependents = { @Dependent(type = ServerDeployment.class) })
public class ServerReconciler implements Reconciler<Server> {

    @Override
    public UpdateControl<Server> reconcile(Server resource, Context<Server> context) {
        if (resource.getStatus() == null) {
            resource.setStatus(new ServerStatus());
        }

        if (!resource.getSpec().isEula()) {
            resource.getStatus().setPhase("BlockedByEula");
            return UpdateControl.patchStatus(resource);
        }

        String phase = context.getSecondaryResource(Deployment.class)
                .map(d -> {
                    Integer available = d.getStatus() == null ? null : d.getStatus().getAvailableReplicas();
                    return available != null && available > 0 ? "Running" : "Pending";
                })
                .orElse("Pending");

        resource.getStatus().setPhase(phase);
        return UpdateControl.patchStatus(resource);
    }
}
