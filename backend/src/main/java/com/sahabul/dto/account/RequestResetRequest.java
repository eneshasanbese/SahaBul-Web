package com.sahabul.dto.account;

import com.sahabul.validation.ValidEmail;

/** Parola sıfırlamanın 1. adımı: kod isteme. */
public record RequestResetRequest(@ValidEmail String email) {
}
