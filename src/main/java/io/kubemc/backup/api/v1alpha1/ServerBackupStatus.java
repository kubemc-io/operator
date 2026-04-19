package io.kubemc.backup.api.v1alpha1;

public class ServerBackupStatus {

    private String phase;

    public String getPhase() {
        return phase;
    }

    public void setPhase(String phase) {
        this.phase = phase;
    }
}
