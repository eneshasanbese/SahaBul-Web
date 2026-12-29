package com.sahabul.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** İlk sistem yöneticisinin e-postası ve parolası. */
@ConfigurationProperties("app.admin")
public record AdminProperties(String email, String password) {
}
