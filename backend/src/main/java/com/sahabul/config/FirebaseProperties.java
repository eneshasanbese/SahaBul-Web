package com.sahabul.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code credentials}: Firebase hizmet hesabı dosyasının Base64 hâli; boşsa telefon bildirimi gönderilmez. */
@ConfigurationProperties("app.firebase")
public record FirebaseProperties(String credentials) {
}
