package com.vpsautomation.vpsautomation.service;


import com.vpsautomation.vpsautomation.Boundary.Requests.VpsSetupRequest;
import com.vpsautomation.vpsautomation.Boundary.Responses.VpsSetupResponse;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.ChannelExec;

import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;


@Service
public class VpsSetupService {

    public VpsSetupResponse setupVps(VpsSetupRequest request) throws Exception {
        VpsSetupResponse response = new VpsSetupResponse();
        Session session = null;

        try {
            response.addLog("Starting VPS setup for " + request.getIpAddress());

            // Establish SSH connection
            session = createSession(request);
            session.connect(30000);
            response.addLog("✓ SSH connection established");

            // Update system
            executeCommand(session, "sudo apt-get update -y", response);
            response.addLog("✓ System updated");

            // Install Docker
            installDocker(session, response);

            // Configure firewall
            configureFirewall(session, response);

            // Pull and run Docker image
            if (request.getDockerImage() != null && !request.getDockerImage().isEmpty()) {
                deployDockerImage(session, request, response);
            }

            response.setSuccess(true);
            response.setMessage("VPS setup completed successfully!");

        } catch (Exception e) {
            response.setSuccess(false);
            response.setMessage("Error: " + e.getMessage());
            response.addLog("✗ Setup failed: " + e.getMessage());
            throw e;
        } finally {
            if (session != null && session.isConnected()) {
                session.disconnect();
                response.addLog("SSH connection closed");
            }
        }

        return response;
    }
    private Session createSession(VpsSetupRequest request) throws JSchException {
        JSch jsch = new JSch();

        if (request.getSshKey() != null && !request.getSshKey().isEmpty()) {
            jsch.addIdentity("key", request.getSshKey().getBytes(), null, null);
        }

        Session session = jsch.getSession(request.getUsername(), request.getIpAddress(), 22);

        if (request.getPassword() != null && !request.getPassword().isEmpty()) {
            session.setPassword(request.getPassword());
        }

        session.setConfig("StrictHostKeyChecking", "no");
        return session;
    }
    private void installDocker(Session session, VpsSetupResponse response) throws Exception {
        response.addLog("Installing Docker...");

        String[] commands = {
                "sudo apt-get install -y ca-certificates curl gnupg lsb-release",
                "sudo mkdir -p /etc/apt/keyrings",
                "curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg",
                "echo \"deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu $(lsb_release -cs) stable\" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null",
                "sudo apt-get update -y",
                "sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin",
                "sudo usermod -aG docker " + session.getUserName(),
                "sudo systemctl enable docker",
                "sudo systemctl start docker"
        };

        for (String cmd : commands) {
            executeCommand(session, cmd, response);
        }

        response.addLog("✓ Docker installed and configured");
    }
    private void configureFirewall(Session session, VpsSetupResponse response) throws Exception {
        response.addLog("Configuring UFW firewall...");

        String[] commands = {
                "sudo apt-get install -y ufw",
                "sudo ufw --force enable",
                "sudo ufw allow OpenSSH",
                "sudo ufw allow 80/tcp",
                "sudo ufw allow 443/tcp"
        };

        for (String cmd : commands) {
            executeCommand(session, cmd, response);
        }

        response.addLog("✓ Firewall configured");
    }
    private void deployDockerImage(Session session, VpsSetupRequest request, VpsSetupResponse response) throws Exception {
        response.addLog("Deploying Docker image: " + request.getDockerImage());

        String containerName = request.getContainerName() != null ? request.getContainerName() : "app";
        String portMapping = request.getPortMapping() != null ? request.getPortMapping() : "80:80";

        String[] commands = {
                "sudo docker pull " + request.getDockerImage(),
                "sudo docker stop " + containerName + " || true",
                "sudo docker rm " + containerName + " || true",
                "sudo docker run -d --name " + containerName + " -p " + portMapping + " --restart unless-stopped " + request.getDockerImage()
        };

        for (String cmd : commands) {
            executeCommand(session, cmd, response);
        }

        response.addLog("✓ Docker container deployed: " + containerName);
    }
    private String executeCommand(Session session, String command, VpsSetupResponse response) throws Exception {
        ChannelExec channel = (ChannelExec) session.openChannel("exec");
        channel.setCommand(command);

        InputStream in = channel.getInputStream();
        InputStream err = channel.getErrStream();

        channel.connect();

        StringBuilder output = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in));
        String line;
        while ((line = reader.readLine()) != null) {
            output.append(line).append("\n");
        }

        BufferedReader errReader = new BufferedReader(new InputStreamReader(err));
        while ((line = errReader.readLine()) != null) {
            output.append("[ERROR] ").append(line).append("\n");
        }

        channel.disconnect();

        return output.toString();
    }
}