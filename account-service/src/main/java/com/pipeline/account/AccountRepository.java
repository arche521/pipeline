package com.pipeline.account;

import jakarta.annotation.PostConstruct;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {

    private final JdbcTemplate jdbcTemplate;
    private final AuthProperties properties;

    public AccountRepository(JdbcTemplate jdbcTemplate, AuthProperties properties) {
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
    }

    @PostConstruct
    void initialize() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS account_users (
                    id BIGSERIAL PRIMARY KEY,
                    username VARCHAR(100) UNIQUE NOT NULL,
                    password_hash VARCHAR(200) NOT NULL,
                    display_name VARCHAR(200) NOT NULL,
                    enabled BOOLEAN NOT NULL DEFAULT TRUE,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);

        String username = normalize(properties.getSeedUsername());
        if (username == null) {
            return;
        }

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM account_users WHERE username = ?",
                Integer.class,
                username
        );
        if (count != null && count > 0) {
            return;
        }

        jdbcTemplate.update(
                """
                INSERT INTO account_users (username, password_hash, display_name, enabled)
                VALUES (?, ?, ?, TRUE)
                """,
                username,
                PasswordHasher.hash(properties.getSeedPassword()),
                blankToDefault(properties.getSeedDisplayName(), username)
        );
    }

    public Optional<AccountUser> findEnabledByUsername(String username) {
        String normalized = normalize(username);
        if (normalized == null) {
            return Optional.empty();
        }

        return jdbcTemplate.query(
                """
                SELECT id, username, password_hash, display_name
                FROM account_users
                WHERE username = ?
                  AND enabled = TRUE
                """,
                (rs, rowNum) -> new AccountUser(
                        rs.getLong("id"),
                        rs.getString("username"),
                        rs.getString("password_hash"),
                        rs.getString("display_name")
                ),
                normalized
        ).stream().findFirst();
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String blankToDefault(String value, String defaultValue) {
        String normalized = normalize(value);
        return normalized == null ? defaultValue : normalized;
    }

    public record AccountUser(long id, String username, String passwordHash, String displayName) {}
}
