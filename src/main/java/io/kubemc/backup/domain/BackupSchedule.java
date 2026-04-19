package io.kubemc.backup.domain;

public record BackupSchedule(String schedule, String targetRef, String targetKind, String storageLocation, int retention) {
}
