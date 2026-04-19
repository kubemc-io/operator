package io.kubemc.proxy.api.v1alpha1;

public class ProxyStatus {

    private String phase;
    private int readyReplicas;

    public String getPhase() {
        return phase;
    }

    public void setPhase(String phase) {
        this.phase = phase;
    }

    public int getReadyReplicas() {
        return readyReplicas;
    }

    public void setReadyReplicas(int readyReplicas) {
        this.readyReplicas = readyReplicas;
    }
}
