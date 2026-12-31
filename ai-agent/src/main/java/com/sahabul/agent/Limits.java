package com.sahabul.agent;

import java.time.Duration;

/** Bir çalışmanın sınırları. Değerler WEB-PLAN.md'deki tabloyla aynıdır. */
record Limits(int tests, int requests, Duration time) {

	static final Limits DEFAULT = new Limits(5, 50, Duration.ofMinutes(15));

}
