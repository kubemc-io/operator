package io.kubemc.config.api.v1alpha1;

public class BlockStoreRef {

    private String storageClass;

    public String getStorageClass() {
        return storageClass;
    }

    public void setStorageClass(String storageClass) {
        this.storageClass = storageClass;
    }
}
