package io.kubemc.server.domain;

public record DeploymentReadiness(boolean ready) {

    public static DeploymentReadiness available() {
        return new DeploymentReadiness(true);
    }

    public static DeploymentReadiness unavailable() {
        return new DeploymentReadiness(false);
    }
}
