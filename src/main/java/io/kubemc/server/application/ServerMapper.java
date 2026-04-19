package io.kubemc.server.application;

import io.kubemc.server.api.v1alpha1.Server;
import io.kubemc.server.api.v1alpha1.ServerStatus;
import io.kubemc.server.domain.ServerLifecycle;

final class ServerMapper {

    private ServerMapper() {
    }

    static io.kubemc.server.domain.Server toDomain(Server cr) {
        return new io.kubemc.server.domain.Server(
                cr.getMetadata().getName(),
                cr.getSpec().getVersion(),
                cr.getSpec().isEula(),
                ServerLifecycle.PENDING);
    }

    static void applyStatus(io.kubemc.server.domain.Server aggregate, Server cr) {
        if (cr.getStatus() == null) {
            cr.setStatus(new ServerStatus());
        }
        cr.getStatus().setPhase(toWirePhase(aggregate.lifecycle()));
    }

    private static String toWirePhase(ServerLifecycle lifecycle) {
        return switch (lifecycle) {
            case PENDING -> "Pending";
            case RUNNING -> "Running";
            case BLOCKED_BY_EULA -> "BlockedByEula";
        };
    }
}
