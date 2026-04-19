package io.kubemc.artifact.domain.resourcepack.model;

import java.util.Map;

public class ResourcePackConfigSpec {

    private String bindingRef;
    private Map<String, String> files;

    public String getBindingRef() {
        return bindingRef;
    }

    public void setBindingRef(String bindingRef) {
        this.bindingRef = bindingRef;
    }

    public Map<String, String> getFiles() {
        return files;
    }

    public void setFiles(Map<String, String> files) {
        this.files = files;
    }
}
