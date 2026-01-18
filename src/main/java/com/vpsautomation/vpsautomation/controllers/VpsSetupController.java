package com.vpsautomation.vpsautomation.controllers;

import com.vpsautomation.vpsautomation.service.VpsSetupService;
import com.vpsautomation.vpsautomation.Boundary.Requests.VpsSetupRequest;
import com.vpsautomation.vpsautomation.Boundary.Responses.VpsSetupResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/vps")
@CrossOrigin(origins = "*")
public class VpsSetupController {
  @Autowired
  private VpsSetupService vpsSetupService;

  @PostMapping("/setup")
  public ResponseEntity<VpsSetupResponse> setupVps(@RequestBody VpsSetupRequest request) {
    try {
      VpsSetupResponse response = vpsSetupService.setupVps(request);
      return ResponseEntity.ok(response);
    } catch (Exception e) {
      VpsSetupResponse errorResponse = new VpsSetupResponse();
      errorResponse.setSuccess(false);
      errorResponse.setMessage("Setup failed: " + e.getMessage());
      return ResponseEntity.badRequest().body(errorResponse);
    }
  }

  @GetMapping("/health")
  public ResponseEntity<String> health() {
    return ResponseEntity.ok("VPS Automation Service is running");
  }
}
