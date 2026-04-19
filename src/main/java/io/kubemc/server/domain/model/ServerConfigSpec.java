package io.kubemc.server.domain.model;

import java.util.Map;

public class ServerConfigSpec {

    private String serverRef;
    private Map<String, String> files;

    public String getServerRef() {
        return serverRef;
    }

    public void setServerRef(String serverRef) {
        this.serverRef = serverRef;
    }

    public Map<String, String> getFiles() {
        return files;
    }

    public void setFiles(Map<String, String> files) {
        this.files = files;
    }
}
