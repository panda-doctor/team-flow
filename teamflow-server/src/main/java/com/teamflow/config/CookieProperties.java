package com.teamflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.cookie")
public record CookieProperties(
        @DefaultValue("tf_refresh") String refreshName,
        @DefaultValue("false") boolean secure,
        @DefaultValue("Lax") String sameSite,
        @DefaultValue("/api/auth") String refreshPath,
        String domain) {
}
