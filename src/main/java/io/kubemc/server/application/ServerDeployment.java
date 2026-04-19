package io.kubemc.server.application;

import java.util.List;
import java.util.Map;

import io.fabric8.kubernetes.api.model.ContainerPortBuilder;
import io.fabric8.kubernetes.api.model.EnvVarBuilder;
import io.fabric8.kubernetes.api.model.apps.Deployment;
import io.fabric8.kubernetes.api.model.apps.DeploymentBuilder;
import io.javaoperatorsdk.operator.api.reconciler.Context;
import io.javaoperatorsdk.operator.processing.dependent.kubernetes.CRUDKubernetesDependentResource;
import io.javaoperatorsdk.operator.processing.dependent.kubernetes.KubernetesDependent;
import io.kubemc.server.api.v1alpha1.Server;

@KubernetesDependent
public class ServerDeployment extends CRUDKubernetesDependentResource<Deployment, Server> {

    private static final String IMAGE = "itzg/minecraft-server:latest";
    private static final int PORT = 25565;

    public ServerDeployment() {
        super(Deployment.class);
    }

    @Override
    protected Deployment desired(Server server, Context<Server> context) {
        String name = server.getMetadata().getName();
        String namespace = server.getMetadata().getNamespace();
        Map<String, String> labels = Map.of("app", name, "kubemc.io/kind", "MinecraftServer");

        return new DeploymentBuilder()
                .withNewMetadata()
                .withName(name)
                .withNamespace(namespace)
                .withLabels(labels)
                .endMetadata()
                .withNewSpec()
                .withReplicas(1)
                .withNewSelector().withMatchLabels(labels).endSelector()
                .withNewTemplate()
                .withNewMetadata().withLabels(labels).endMetadata()
                .withNewSpec()
                .addNewContainer()
                .withName("minecraft")
                .withImage(IMAGE)
                .withEnv(List.of(
                        new EnvVarBuilder().withName("EULA").withValue(Boolean.toString(server.getSpec().isEula())).build(),
                        new EnvVarBuilder().withName("VERSION").withValue(server.getSpec().getVersion()).build()))
                .withPorts(new ContainerPortBuilder().withContainerPort(PORT).withName("minecraft").build())
                .endContainer()
                .endSpec()
                .endTemplate()
                .endSpec()
                .build();
    }
}
