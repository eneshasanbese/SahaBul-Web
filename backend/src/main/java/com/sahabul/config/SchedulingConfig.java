package com.sahabul.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** {@code scheduler/} altındaki görevlerin zamanı gelince çalışmasını sağlar. */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
