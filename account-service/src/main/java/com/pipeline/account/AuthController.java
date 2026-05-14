package com.pipeline.account;

import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

    private final AccountRepository accountRepository;
    private final TokenService tokenService;

    public AuthController(AccountRepository accountRepository, TokenService tokenService) {
        this.accountRepository = accountRepository;
        this.tokenService = tokenService;
    }

    @PostMapping("/api/v1/auth/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request) {
        String username = normalize(request == null ? null : request.username());
        String password = request == null ? null : request.password();

        if (username == null || password == null || password.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(LoginResponse.failed("username and password are required"));
        }

        return accountRepository.findEnabledByUsername(username)
                .filter(user -> PasswordHasher.verify(password, user.passwordHash()))
                .map(user -> {
                    TokenService.IssuedToken issued = tokenService.issue(user.username());
                    return ResponseEntity.ok(new LoginResponse(
                            true,
                            issued.token(),
                            user.username(),
                            user.displayName(),
                            issued.expiresAt(),
                            "authenticated"
                    ));
                })
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(LoginResponse.failed("invalid username or password")));
    }

    @PostMapping("/api/v1/auth/validate")
    public ResponseEntity<ValidateResponse> validate(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody(required = false) ValidateRequest request
    ) {
        String token = bearerToken(authorization);
        if (token == null && request != null) {
            token = normalize(request.token());
        }

        TokenService.ValidationResult result = tokenService.validate(token);
        if (!result.valid()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new ValidateResponse(false, null, null));
        }

        return ResponseEntity.ok(new ValidateResponse(true, result.username(), result.expiresAt()));
    }

    @PostMapping("/api/v1/auth/logout")
    public ResponseEntity<Map<String, Object>> logout() {
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/api/v1/auth/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of("ok", true, "service", "account-service"));
    }

    private static String bearerToken(String authorization) {
        String value = normalize(authorization);
        if (value == null) {
            return null;
        }
        if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return normalize(value.substring(7));
        }
        return value;
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public record LoginRequest(String username, String password) {}

    public record LoginResponse(
            boolean authenticated,
            String token,
            String username,
            String displayName,
            Instant expiresAt,
            String message
    ) {
        static LoginResponse failed(String message) {
            return new LoginResponse(false, null, null, null, null, message);
        }
    }

    public record ValidateRequest(String token) {}

    public record ValidateResponse(boolean valid, String username, Instant expiresAt) {}
}
