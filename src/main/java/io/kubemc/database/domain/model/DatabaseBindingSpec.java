package io.kubemc.database.domain.model;

public class DatabaseBindingSpec {

    private String type;
    private String storage;

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getStorage() {
        return storage;
    }

    public void setStorage(String storage) {
        this.storage = storage;
    }
}
