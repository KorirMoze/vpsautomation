package com.vpsautomation.vpsautomation.Boundary.Responses;

import java.util.ArrayList;
import java.util.List;

public class VpsSetupResponse {
    private boolean success;
    private String message;
    private List<String> executionLog;

    // Constructor
    public VpsSetupResponse() {
        this.executionLog = new ArrayList<>();
    }

    // Getters
    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public List<String> getExecutionLog() {
        return executionLog;
    }

    // Setters
    public void setSuccess(boolean success) {
        this.success = success;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public void setExecutionLog(List<String> executionLog) {
        this.executionLog = executionLog;
    }

    // Helper method to add log entries
    public void addLog(String log) {
        if (this.executionLog == null) {
            this.executionLog = new ArrayList<>();
        }
        this.executionLog.add(log);
    }
}
