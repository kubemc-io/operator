package io.kubemc.config.api.v1alpha1;

public class RegistryRef {

    private String kind;
    private String endpoint;
    private String pullSecretRef;

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getPullSecretRef() {
        return pullSecretRef;
    }

    public void setPullSecretRef(String pullSecretRef) {
        this.pullSecretRef = pullSecretRef;
    }
}
