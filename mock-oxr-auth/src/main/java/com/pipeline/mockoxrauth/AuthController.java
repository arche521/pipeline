package com.pipeline.mockoxrauth;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

    @PostMapping("/auth/token")
    public ResponseEntity<?> token(@RequestBody TokenRequest req) {
        String email = req.email() == null ? "" : req.email().trim();
        String password = req.password() == null ? "" : req.password();

        if (email.isBlank() || password.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("detail", "email and password are required"));
        }

        // Mock rule:
        // - Only one fixed credential succeeds.
        boolean allowedEmail = "test@kisti.re.kr".equalsIgnoreCase(email)
                || "oxr@kisti.re.kr".equalsIgnoreCase(email);
        if (!allowedEmail || !"1234".equals(password)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("detail", "invalid credentials"));
        }

        String token = "mock-jwt-" + UUID.randomUUID();
        return ResponseEntity.ok(new TokenResponse(token, "bearer", 3600, Instant.now().plusSeconds(3600).toString()));
    }

    public record TokenRequest(String email, String password) {}

    public record TokenResponse(
            String access_token,
            String token_type,
            int expires_in,
            String expires_at
    ) {}
}
