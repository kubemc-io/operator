package io.kubemc.backup.domain.model;

public class DatabaseBackupStatus {

    private String phase;

    public String getPhase() {
        return phase;
    }

    public void setPhase(String phase) {
        this.phase = phase;
    }
}
