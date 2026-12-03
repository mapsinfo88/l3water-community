package com.l3water.mobile.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "mobile")
public class MobileRoutesProperties {

    private Map<String, String> upstream = new LinkedHashMap<>();

    private Map<String, String> routes = new LinkedHashMap<>();

    private int maxBatchItems = 100;

    private int timeoutMs = 8000;

    public Map<String, String> getUpstream() {
        return upstream;
    }

    public void setUpstream(Map<String, String> upstream) {
        this.upstream = upstream;
    }

    public Map<String, String> getRoutes() {
        return routes;
    }

    public void setRoutes(Map<String, String> routes) {
        this.routes = routes;
    }

    public int getMaxBatchItems() {
        return maxBatchItems;
    }

    public void setMaxBatchItems(int maxBatchItems) {
        this.maxBatchItems = maxBatchItems;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public Route route(String taskType) {

        if (taskType == null) {
            return null;
        }
        String raw = routes.get(taskType);
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String[] parts = raw.split(":", -1);
        if (parts.length < 2) {
            return null;
        }
        String domain = parts[0].trim();
        String submitPath = parts[1].trim();
        String finishPath = parts.length >= 3 ? parts[2].trim() : "";

        String acceptPath = parts.length >= 4 ? parts[3].trim() : "";
        if (acceptPath.isEmpty()) {
            acceptPath = deriveAcceptPath(submitPath);
        }

        String refusePath = parts.length >= 5 ? parts[4].trim() : "";
        if (refusePath.isEmpty()) {
            refusePath = deriveRefusePath(acceptPath);
        }

        String base = upstream.get(domain);
        if (base == null || base.isBlank() || submitPath.isEmpty()) {
            return null;
        }
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return new Route(domain, base, submitPath, finishPath, acceptPath, refusePath);
    }

    private static String deriveAcceptPath(String submitPath) {
        int slash = submitPath.lastIndexOf('/');
        String dir = slash >= 0 ? submitPath.substring(0, slash + 1) : "";
        String name = slash >= 0 ? submitPath.substring(slash + 1) : submitPath;
        if (name.startsWith("submit") && name.endsWith("Mobile")) {
            return dir + "accept"
                    + name.substring("submit".length(), name.length() - "Mobile".length()) + "Task";
        }
        return submitPath;
    }

    private static String deriveRefusePath(String acceptPath) {
        if (acceptPath == null || acceptPath.isEmpty()) {
            return "";
        }
        int slash = acceptPath.lastIndexOf('/');
        String dir = slash >= 0 ? acceptPath.substring(0, slash + 1) : "";
        String name = slash >= 0 ? acceptPath.substring(slash + 1) : acceptPath;
        if (name.startsWith("accept") && name.endsWith("Task")) {
            return dir + "refuse"
                    + name.substring("accept".length(), name.length() - "Task".length()) + "Task";
        }
        return "";
    }

    public record Route(String domain, String baseUrl, String submitPath, String finishPath,
                        String acceptPath, String refusePath) {

        public boolean hasSeparateFinish() {
            return finishPath != null && !finishPath.isEmpty();
        }

        public boolean hasRefuse() {
            return refusePath != null && !refusePath.isEmpty();
        }

        public String pathFor(String action) {
            if ("start".equalsIgnoreCase(action)) {
                return acceptPath;
            }
            if ("refuse".equalsIgnoreCase(action)) {
                return refusePath == null ? "" : refusePath;
            }
            boolean isFinish = "finish".equalsIgnoreCase(action)
                    || "complete".equalsIgnoreCase(action);
            return isFinish && hasSeparateFinish() ? finishPath : submitPath;
        }

        public String urlFor(String action) {
            return baseUrl + pathFor(action);
        }
    }
}
