package com.vpsautomation.vpsautomation.Boundary.Responses;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
public class VpsSetupResponse {
    private boolean success;
    private String message;
    private List<String> executionLog = new ArrayList<>();

    // Custom method stays
    public void addLog(String log) {
        this.executionLog.add(log);
    }
}
