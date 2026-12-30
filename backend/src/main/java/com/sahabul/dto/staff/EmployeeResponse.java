package com.sahabul.dto.staff;

import java.time.Instant;

/** Süren çalışan. {@code id}, işe giriş kaydınındır; kullanıcının değildir. */
public record EmployeeResponse(Long id, String fullName, String email, Instant startedAt) {
}
