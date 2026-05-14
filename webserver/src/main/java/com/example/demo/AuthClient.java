package com.example.demo;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class AuthClient {

    private final RestTemplate rest = new RestTemplate();

    @Value("${auth.account-base-url:http://localhost:8092}")
    private String accountBaseUrl;

    public Optional<LoginResult> login(String username, String password) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, String> body = Map.of(
                "email", username == null ? "" : username,
                "password", password == null ? "" : password
        );

        try {
            ResponseEntity<LoginResponse> response = rest.exchange(
                    normalizeBaseUrl(accountBaseUrl) + "/auth/token",
                    HttpMethod.POST,
                    new HttpEntity<>(body, headers),
                    LoginResponse.class
            );

            LoginResponse payload = response.getBody();
            if (!response.getStatusCode().is2xxSuccessful()
                    || payload == null
                    || isBlank(payload.accessToken())) {
                return Optional.empty();
            }

            return Optional.of(new LoginResult(
                    payload.accessToken(),
                    username,
                    username,
                    null
            ));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public boolean validate(String token) {
        return !isBlank(token);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "http://localhost:8092";
        }
        String trimmed = baseUrl.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    public record LoginResult(String token, String username, String displayName, Instant expiresAt) {}

    public record LoginResponse(
            @JsonProperty("access_token") String accessToken
    ) {}

}
