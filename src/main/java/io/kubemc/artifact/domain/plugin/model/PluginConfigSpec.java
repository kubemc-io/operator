package io.kubemc.artifact.domain.plugin.model;

import java.util.Map;

public class PluginConfigSpec {

    private String bindingRef;
    private String mountPath;
    private Map<String, String> files;

    public String getBindingRef() {
        return bindingRef;
    }

    public void setBindingRef(String bindingRef) {
        this.bindingRef = bindingRef;
    }

    public String getMountPath() {
        return mountPath;
    }

    public void setMountPath(String mountPath) {
        this.mountPath = mountPath;
    }

    public Map<String, String> getFiles() {
        return files;
    }

    public void setFiles(Map<String, String> files) {
        this.files = files;
    }
}
