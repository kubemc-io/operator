package io.kubemc.proxy.api.v1alpha1;

import java.util.List;

public class ProxyDataSpec {

    private String proxyRef;
    private List<String> trackedPaths;
    private int intervalSeconds;
    private int retentionDays;

    public String getProxyRef() {
        return proxyRef;
    }

    public void setProxyRef(String proxyRef) {
        this.proxyRef = proxyRef;
    }

    public List<String> getTrackedPaths() {
        return trackedPaths;
    }

    public void setTrackedPaths(List<String> trackedPaths) {
        this.trackedPaths = trackedPaths;
    }

    public int getIntervalSeconds() {
        return intervalSeconds;
    }

    public void setIntervalSeconds(int intervalSeconds) {
        this.intervalSeconds = intervalSeconds;
    }

    public int getRetentionDays() {
        return retentionDays;
    }

    public void setRetentionDays(int retentionDays) {
        this.retentionDays = retentionDays;
    }
}
