package com.vpsautomation.vpsautomation.service;

import com.jcraft.jsch.*;
import com.vpsautomation.vpsautomation.Boundary.Requests.VpsSetupRequest;
import com.vpsautomation.vpsautomation.Boundary.Responses.VpsSetupResponse;
import org.springframework.stereotype.Service;

import java.io.*;
import java.util.Arrays;
import java.util.List;

@Service
public class VpsSetupService {

    public VpsSetupResponse setupVps(VpsSetupRequest request) throws Exception {
        VpsSetupResponse response = new VpsSetupResponse();
        Session session = null;

        try {
            response.addLog("Starting VPS setup for " + request.getIpAddress());

            // Establish SSH session
            session = createSession(request);
            session.connect(30_000);
            response.addLog("✓ SSH connection established to " + request.getIpAddress());

            // Create non-root user (deploy) if needed and install their public key
            String newUser = "deploy";
            createUserAndAddKey(session, newUser, request.getSshKey(), response);

            // Update package index
            execAndLog(session, "sudo apt-get update -y", response);

            // Install Docker if not present
            installDockerIfNeeded(session, response);

            // Ensure newUser is in docker group
            execAndLog(session, "sudo usermod -aG docker " + newUser + " || true", response);

            // Configure UFW: allow SSH and app ports before enabling
            configureFirewall(session, request.getPortMapping(), response);

            // Deploy Docker image if provided
            if (request.getDockerImage() != null && !request.getDockerImage().isEmpty()) {
                deployDockerImage(session, request, newUser, response);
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

        // If request.getSshKey() contains a private key (PEM) and you want to use it for auth,
        // you'd add it like: jsch.addIdentity("key", privateKeyBytes, null, null);
        // Here we treat request.sshKey as a public key that will be installed for the new user.
        Session session = jsch.getSession(request.getUsername(), request.getIpAddress(), 22);
        if (request.getPassword() != null && !request.getPassword().isEmpty()) {
            session.setPassword(request.getPassword());
        }
        session.setConfig("StrictHostKeyChecking", "no");
        return session;
    }

    private void createUserAndAddKey(Session session, String username, String publicKey, VpsSetupResponse response) throws Exception {
        response.addLog("Ensuring user '" + username + "' exists...");

        // Create user if it doesn't exist
        execAndLog(session, "id -u " + username + " >/dev/null 2>&1 || sudo useradd -m -s /bin/bash " + username, response);

        if (publicKey != null && !publicKey.trim().isEmpty()) {
            response.addLog("Uploading provided public key for user '" + username + "'...");

            // Upload the public key to a temp location via SFTP
            ChannelSftp sftp = null;
            String remoteTmp = "/root/" + username + "_pubkey.tmp";
            try {
                sftp = (ChannelSftp) session.openChannel("sftp");
                sftp.connect(10_000);
                try (InputStream is = new ByteArrayInputStream(publicKey.getBytes())) {
                    sftp.put(is, remoteTmp);
                }
            } finally {
                if (sftp != null && sftp.isConnected()) sftp.disconnect();
            }

            // Append the temp key into the target user's authorized_keys and set ownership/permissions
            StringBuilder addKeyCmd = new StringBuilder();
            addKeyCmd.append("sudo mkdir -p /home/").append(username).append("/.ssh && ");
            addKeyCmd.append("sudo touch /home/").append(username).append("/.ssh/authorized_keys && ");
            addKeyCmd.append("sudo cat ").append(remoteTmp).append(" >> /home/").append(username).append("/.ssh/authorized_keys && ");
            addKeyCmd.append("sudo chown -R ").append(username).append(":").append(username).append(" /home/").append(username).append("/.ssh && ");
            addKeyCmd.append("sudo chmod 700 /home/").append(username).append("/.ssh && sudo chmod 600 /home/").append(username).append("/.ssh/authorized_keys && ");
            addKeyCmd.append("sudo rm -f ").append(remoteTmp);

            execAndLog(session, addKeyCmd.toString(), response);
            response.addLog("✓ Public key installed for user '" + username + "'");
        } else {
            response.addLog("No public key provided — skipping key upload (ensure the user can SSH in another way).");
        }
    }

    private void installDockerIfNeeded(Session session, VpsSetupResponse response) throws Exception {
        response.addLog("Checking for Docker...");

        // Check if docker exists
        String checkDocker = "command -v docker >/dev/null 2>&1 && echo 'present' || echo 'absent'";
        String out = execAndReturn(session, checkDocker, response).trim();

        if ("present".equals(out)) {
            response.addLog("✓ Docker already installed");
            // ensure service is running/enabled
            execAndLog(session, "sudo systemctl enable --now docker || true", response);
            return;
        }

        response.addLog("Installing Docker (using the official repository)...");

        List<String> commands = Arrays.asList(
                "sudo apt-get install -y ca-certificates curl gnupg lsb-release",
                "sudo mkdir -p /etc/apt/keyrings",
                "curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg",
                "echo \"deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu $(lsb_release -cs) stable\" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null",
                "sudo apt-get update -y",
                "sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin",
                "sudo systemctl enable --now docker"
        );

        for (String cmd : commands) {
            execAndLog(session, cmd, response);
        }

        response.addLog("✓ Docker installed and running");
    }

    private void configureFirewall(Session session, String portMapping, VpsSetupResponse response) throws Exception {
        response.addLog("Configuring UFW (allow SSH and application ports)...");

        // Install ufw if missing
        execAndLog(session, "sudo apt-get install -y ufw", response);

        // Allow SSH before enabling
        execAndLog(session, "sudo ufw allow OpenSSH || true", response);

        // Allow ports from portMapping if provided (e.g. "80:80" or "8080:80,443:443")
        if (portMapping != null && !portMapping.isEmpty()) {
            String[] mappings = portMapping.split(",");
            for (String m : mappings) {
                String hostPort = m.trim().split(":")[0];
                if (!hostPort.isEmpty()) {
                    execAndLog(session, "sudo ufw allow " + hostPort + "/tcp || true", response);
                }
            }
        }

        // Enable UFW (force)
        execAndLog(session, "sudo ufw --force enable || true", response);

        response.addLog("✓ Firewall configured");
    }

    private void deployDockerImage(Session session, VpsSetupRequest request, String runAsUser, VpsSetupResponse response) throws Exception {
        response.addLog("Deploying Docker image: " + request.getDockerImage());

        String containerName = (request.getContainerName() != null && !request.getContainerName().isEmpty())
                ? request.getContainerName() : "app";

        String portMapping = (request.getPortMapping() != null && !request.getPortMapping().isEmpty())
                ? request.getPortMapping() : "80:80";

        // Pull, stop/remove existing and run new container
        execAndLog(session, "sudo docker pull " + request.getDockerImage(), response);
        execAndLog(session, "sudo docker stop " + containerName + " || true", response);
        execAndLog(session, "sudo docker rm " + containerName + " || true", response);

        // Run container (note: for multi-tenant you must add resource limits)
        String dockerRunCmd = "sudo docker run -d --name " + containerName + " -p " + portMapping + " --restart unless-stopped " + request.getDockerImage();
        execAndLog(session, dockerRunCmd, response);

        response.addLog("✓ Docker container deployed: " + containerName);
    }

    /**
     * Execute a command on the remote host, stream output into response logs and return the output.
     * This merges stderr into stdout by executing "2>&1" on the remote shell.
     */
    private String execAndReturn(Session session, String command, VpsSetupResponse response) throws Exception {
        // run via sh -c so we can use shell features like 2>&1
        String wrapped = "sh -c \"" + escapeDoubleQuotes(command) + " 2>&1\"";
        ChannelExec channel = (ChannelExec) session.openChannel("exec");
        channel.setCommand(wrapped);
        channel.setPty(true); // may help with sudo output on some distros

        InputStream in = channel.getInputStream();
        channel.connect();

        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in))) {
            String line;
            while (true) {
                while ((line = reader.readLine()) != null) {
                    response.addLog(line);
                    output.append(line).append("\n");
                }
                if (channel.isClosed()) {
                    int exitStatus = channel.getExitStatus();
                    channel.disconnect();
                    if (exitStatus != 0) {
                        throw new RuntimeException("Command failed (exit " + exitStatus + "): " + command);
                    }
                    break;
                }
                // Sleep a short while to wait for more output
                Thread.sleep(100);
            }
        } finally {
            if (channel.isConnected()) channel.disconnect();
        }
        return output.toString();
    }

    private void execAndLog(Session session, String command, VpsSetupResponse response) throws Exception {
        execAndReturn(session, command, response);
    }

    private String escapeDoubleQuotes(String s) {
        return s.replace("\"", "\\\"");
    }
}