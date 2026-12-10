package com.promote.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** All PROMOTE settings (prefix "promote"). Validated at startup; error messages never contain the secret value. */
@ConfigurationProperties(prefix = "promote")
public record PromoteProperties(
        String jwtSecret,
        @DefaultValue("60") long accessTokenMinutes,
        @DefaultValue("http://localhost:5173") String corsAllowedOrigins,
        @DefaultValue("./storage") String uploadDir,
        @DefaultValue("25") long maxUploadMb,
        @DefaultValue("http://localhost:8000") String aiServiceUrl,
        @DefaultValue("5") int loginRateLimit,
        @DefaultValue("60") int loginRateWindowSeconds) {

    public PromoteProperties {
        String s = jwtSecret == null ? "" : jwtSecret;
        if (s.length() < 32 || s.toLowerCase().startsWith("change") || s.toLowerCase().startsWith("your")) {
            throw new IllegalStateException(
                    "Configuration error: JWT_SECRET must be set to a random value of at least 32 characters (value not shown).");
        }
        if (accessTokenMinutes < 1 || accessTokenMinutes > 1440) {
            throw new IllegalStateException("Configuration error: ACCESS_TOKEN_MINUTES must be between 1 and 1440.");
        }
        if (maxUploadMb < 1) {
            throw new IllegalStateException("Configuration error: MAX_UPLOAD_MB must be at least 1.");
        }
    }

    public List<String> corsOrigins() {
        return Arrays.stream(corsAllowedOrigins.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
    }
}
