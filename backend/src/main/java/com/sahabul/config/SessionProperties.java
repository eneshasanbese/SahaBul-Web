package com.sahabul.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code idleDays}: bu kadar gün kullanılmayan oturum geçersizdir. */
@ConfigurationProperties("app.session")
public record SessionProperties(int idleDays) {
}
