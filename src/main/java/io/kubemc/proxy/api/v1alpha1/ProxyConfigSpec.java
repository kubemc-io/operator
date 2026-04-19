package io.kubemc.proxy.api.v1alpha1;

import java.util.Map;

public class ProxyConfigSpec {

    private String proxyRef;
    private Map<String, String> files;

    public String getProxyRef() {
        return proxyRef;
    }

    public void setProxyRef(String proxyRef) {
        this.proxyRef = proxyRef;
    }

    public Map<String, String> getFiles() {
        return files;
    }

    public void setFiles(Map<String, String> files) {
        this.files = files;
    }
}
