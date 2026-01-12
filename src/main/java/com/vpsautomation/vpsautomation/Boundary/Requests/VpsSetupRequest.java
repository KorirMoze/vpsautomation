package com.vpsautomation.vpsautomation.Boundary.Requests;

import lombok.Data;

@Data
public class VpsSetupRequest {
    private String ipAddress;
    private String username;
    private String password;
    private String sshKey;
    private String dockerImage;
    private String containerName;
    private String portMapping;
}
