package com.sahabul.dto.pitch;

/** Yöneticinin işletme ayrıntısında gördüğü saha satırı. */
public record PitchStatusResponse(Long id, String name, PitchStatus status) {
}
