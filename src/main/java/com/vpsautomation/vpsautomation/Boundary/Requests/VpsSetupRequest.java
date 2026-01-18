package com.vpsautomation.vpsautomation.Boundary.Requests;
public class VpsSetupRequest {
    private String ipAddress;
    private String username;
    private String password;
    private String sshKey;
    private String dockerImage;
    private String containerName;
    private String portMapping;

    // Constructor
    public VpsSetupRequest() {
    }

    // Getters
    public String getIpAddress() {
        return ipAddress;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getSshKey() {
        return sshKey;
    }

    public String getDockerImage() {
        return dockerImage;
    }

    public String getContainerName() {
        return containerName;
    }

    public String getPortMapping() {
        return portMapping;
    }

    // Setters
    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public void setSshKey(String sshKey) {
        this.sshKey = sshKey;
    }

    public void setDockerImage(String dockerImage) {
        this.dockerImage = dockerImage;
    }

    public void setContainerName(String containerName) {
        this.containerName = containerName;
    }

    public void setPortMapping(String portMapping) {
        this.portMapping = portMapping;
    }
}
