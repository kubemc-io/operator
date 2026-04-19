package io.kubemc.server.api.v1alpha1;

public class ServerSpec {

    private String version;
    private boolean eula;

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public boolean isEula() {
        return eula;
    }

    public void setEula(boolean eula) {
        this.eula = eula;
    }
}
