package io.kubemc.backup.api.v1alpha1;

public class ServerBackupSpec {

    private String serverRef;
    private String storageLocation;

    public String getServerRef() {
        return serverRef;
    }

    public void setServerRef(String serverRef) {
        this.serverRef = serverRef;
    }

    public String getStorageLocation() {
        return storageLocation;
    }

    public void setStorageLocation(String storageLocation) {
        this.storageLocation = storageLocation;
    }
}
