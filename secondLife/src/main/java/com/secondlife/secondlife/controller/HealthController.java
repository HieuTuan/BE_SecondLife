package com.secondlife.secondlife.controller;

import com.secondlife.secondlife.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    @GetMapping("/health")
    @Operation(summary = "Simple health check", description = "Returns OK when the application is up")
    @SecurityRequirements
    public ResponseEntity<String> simpleHealth() {
        return ResponseEntity.ok("OK");
    }

    @GetMapping("/api/v1/health")
    @Operation(summary = "Application health", description = "Reports that the application can serve HTTP requests")
    @SecurityRequirements
    public ApiResponse<HealthResponse> health() {
        return ApiResponse.success("Application is running", new HealthResponse("UP"));
    }

    public record HealthResponse(String status) {
    }
}
