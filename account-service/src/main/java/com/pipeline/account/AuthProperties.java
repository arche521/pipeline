package com.pipeline.account;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "account.auth")
public class AuthProperties {

    private String tokenSecret = "dev-account-token-secret-change-me";
    private Duration tokenTtl = Duration.ofHours(8);
    private String seedUsername = "admin";
    private String seedPassword = "admin123";
    private String seedDisplayName = "Test Admin";

    public String getTokenSecret() {
        return tokenSecret;
    }

    public void setTokenSecret(String tokenSecret) {
        this.tokenSecret = tokenSecret;
    }

    public Duration getTokenTtl() {
        return tokenTtl;
    }

    public void setTokenTtl(Duration tokenTtl) {
        this.tokenTtl = tokenTtl;
    }

    public String getSeedUsername() {
        return seedUsername;
    }

    public void setSeedUsername(String seedUsername) {
        this.seedUsername = seedUsername;
    }

    public String getSeedPassword() {
        return seedPassword;
    }

    public void setSeedPassword(String seedPassword) {
        this.seedPassword = seedPassword;
    }

    public String getSeedDisplayName() {
        return seedDisplayName;
    }

    public void setSeedDisplayName(String seedDisplayName) {
        this.seedDisplayName = seedDisplayName;
    }
}
