package io.kubemc.server.domain;

public record Server(String name, String version, boolean eula, ServerLifecycle lifecycle) {

    public Server observed(DeploymentReadiness readiness) {
        if (!eula) {
            return new Server(name, version, eula, ServerLifecycle.BLOCKED_BY_EULA);
        }
        ServerLifecycle next = readiness.ready() ? ServerLifecycle.RUNNING : ServerLifecycle.PENDING;
        return new Server(name, version, eula, next);
    }
}
