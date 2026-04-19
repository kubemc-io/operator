package io.kubemc.server.domain.model;

import java.util.List;

public class ServerDataSpec {

    private String serverRef;
    private List<String> trackedPaths;
    private int intervalSeconds;
    private int retentionDays;

    public String getServerRef() {
        return serverRef;
    }

    public void setServerRef(String serverRef) {
        this.serverRef = serverRef;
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
