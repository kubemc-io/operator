package io.kubemc.config.api.v1alpha1;

public class KubeMCConfigStatus {

    private String phase;

    public String getPhase() {
        return phase;
    }

    public void setPhase(String phase) {
        this.phase = phase;
    }
}
