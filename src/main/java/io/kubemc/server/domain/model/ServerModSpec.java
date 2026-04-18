package io.kubemc.server.domain.model;

public class ServerModSpec {

    private String name;
    private String version;
    private String modloader;
    private String serverRef;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getModloader() {
        return modloader;
    }

    public void setModloader(String modloader) {
        this.modloader = modloader;
    }

    public String getServerRef() {
        return serverRef;
    }

    public void setServerRef(String serverRef) {
        this.serverRef = serverRef;
    }
}