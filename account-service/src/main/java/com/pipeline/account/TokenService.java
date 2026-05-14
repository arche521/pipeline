package com.pipeline.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
public class TokenService {

    private static final Base64.Encoder B64_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_DECODER = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final AuthProperties properties;

    public TokenService(ObjectMapper objectMapper, AuthProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public IssuedToken issue(String username) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(properties.getTokenTtl());

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("typ", "JWT");
        header.put("alg", "HS256");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", username);
        payload.put("iat", issuedAt.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());

        try {
            String encodedHeader = encodeJson(header);
            String encodedPayload = encodeJson(payload);
            String signingInput = encodedHeader + "." + encodedPayload;
            String signature = sign(signingInput);
            return new IssuedToken(signingInput + "." + signature, expiresAt);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to issue token", ex);
        }
    }

    public ValidationResult validate(String token) {
        if (token == null || token.isBlank()) {
            return ValidationResult.invalid();
        }

        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            return ValidationResult.invalid();
        }

        String signingInput = parts[0] + "." + parts[1];
        String expectedSignature;
        try {
            expectedSignature = sign(signingInput);
        } catch (Exception ex) {
            return ValidationResult.invalid();
        }

        if (!MessageDigestSupport.constantTimeEquals(expectedSignature, parts[2])) {
            return ValidationResult.invalid();
        }

        try {
            JsonNode payload = objectMapper.readTree(B64_DECODER.decode(parts[1]));
            String username = text(payload, "sub");
            long exp = payload.path("exp").asLong(0L);
            if (username == null || exp <= Instant.now().getEpochSecond()) {
                return ValidationResult.invalid();
            }
            return new ValidationResult(true, username, Instant.ofEpochSecond(exp));
        } catch (Exception ex) {
            return ValidationResult.invalid();
        }
    }

    private String encodeJson(Map<String, Object> value) throws Exception {
        return B64_ENCODER.encodeToString(objectMapper.writeValueAsBytes(value));
    }

    private String sign(String signingInput) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(
                properties.getTokenSecret().getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        ));
        return B64_ENCODER.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text == null || text.isBlank() ? null : text;
    }

    public record IssuedToken(String token, Instant expiresAt) {}

    public record ValidationResult(boolean valid, String username, Instant expiresAt) {
        static ValidationResult invalid() {
            return new ValidationResult(false, null, null);
        }
    }
}
