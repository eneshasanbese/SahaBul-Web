package com.sahabul.dto.account;

/** {@code resendAfterSeconds}: yeni kod istenebilmesine kalan saniye. */
public record CodeSentResponse(long resendAfterSeconds) {
}
