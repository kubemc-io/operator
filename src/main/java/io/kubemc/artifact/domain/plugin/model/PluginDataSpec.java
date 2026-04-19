package io.kubemc.artifact.domain.plugin.model;

import java.util.List;

public class PluginDataSpec {

    private String bindingRef;
    private List<String> trackedPaths;
    private int intervalSeconds;
    private int retentionDays;

    public String getBindingRef() {
        return bindingRef;
    }

    public void setBindingRef(String bindingRef) {
        this.bindingRef = bindingRef;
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
