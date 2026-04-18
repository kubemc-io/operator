package io.kubemc.backup.domain.model;

public class WorldBackupSpec {

    private String worldRef;
    private String storageLocation;

    public String getWorldRef() {
        return worldRef;
    }

    public void setWorldRef(String worldRef) {
        this.worldRef = worldRef;
    }

    public String getStorageLocation() {
        return storageLocation;
    }

    public void setStorageLocation(String storageLocation) {
        this.storageLocation = storageLocation;
    }
}
