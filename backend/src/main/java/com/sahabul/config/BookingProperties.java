package com.sahabul.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code holdMinutes}: seçilen saat ödeme için bu kadar dakika ayrılır (FR-28). */
@ConfigurationProperties("app.booking")
public record BookingProperties(int holdMinutes) {
}
