package io.kubemc.backup.api.v1alpha1;

public class BackupScheduleStatus {

    private String phase;
    private String lastBackupTime;

    public String getPhase() {
        return phase;
    }

    public void setPhase(String phase) {
        this.phase = phase;
    }

    public String getLastBackupTime() {
        return lastBackupTime;
    }

    public void setLastBackupTime(String lastBackupTime) {
        this.lastBackupTime = lastBackupTime;
    }
}
