package io.kubemc.server.application;

import io.fabric8.kubernetes.api.model.apps.Deployment;
import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.api.reconciler.ControllerConfiguration;
import io.javaoperatorsdk.operator.api.reconciler.Reconciler;
import io.javaoperatorsdk.operator.api.reconciler.UpdateControl;
import io.javaoperatorsdk.operator.api.reconciler.Workflow;
import io.javaoperatorsdk.operator.api.reconciler.dependent.Dependent;
import io.kubemc.server.api.v1alpha1.Server;
import io.kubemc.server.domain.DeploymentReadiness;

@ControllerConfiguration
@Workflow(dependents = { @Dependent(type = ServerDeployment.class) })
public class ServerReconciler implements Reconciler<Server> {

    @Override
    public UpdateControl<Server> reconcile(Server resource, Context<Server> context) {
        io.kubemc.server.domain.Server aggregate = ServerMapper.toDomain(resource);
        DeploymentReadiness readiness = context.getSecondaryResource(Deployment.class)
                .map(ServerReconciler::readinessOf)
                .orElse(DeploymentReadiness.unavailable());
        io.kubemc.server.domain.Server next = aggregate.observed(readiness);
        ServerMapper.applyStatus(next, resource);
        return UpdateControl.patchStatus(resource);
    }

    private static DeploymentReadiness readinessOf(Deployment deployment) {
        Integer available = deployment.getStatus() == null ? null : deployment.getStatus().getAvailableReplicas();
        return available != null && available > 0 ? DeploymentReadiness.available() : DeploymentReadiness.unavailable();
    }
}
