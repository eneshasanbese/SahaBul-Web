package com.sahabul.dto.staff;

public record RecipientResponse(Long id, String fullName, String email, RecipientStatus status) {
}
