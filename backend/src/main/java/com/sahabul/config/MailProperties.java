package com.sahabul.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Brevo ayarları. {@code baseUrl} yalnız testte değişir. */
@ConfigurationProperties("app.mail")
public record MailProperties(String apiKey, String from, @DefaultValue("https://api.brevo.com") String baseUrl) {
}
