package com.sahabul.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** {@code @Async} yazılan metotların arka planda çalışmasını sağlar. */
@Configuration
@EnableAsync
public class AsyncConfig {
}
