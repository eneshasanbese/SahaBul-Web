package com.sahabul.dto.account;

/** {@code token}: sonraki isteklerin {@code Authorization: Bearer} başlığına yazılacak anahtar. */
public record SessionResponse(String token, AccountResponse account) {
}
