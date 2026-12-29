package com.sahabul.dto.notification;

import com.sahabul.enums.NotificationTargetType;
import com.sahabul.enums.NotificationType;
import java.time.Instant;

/** {@code pitchId} yalnız {@code REVIEW} hedefinde doludur; Saha yorumları ekranı onunla açılır. */
public record NotificationResponse(Long id, NotificationType type, String title, String body,
		NotificationTargetType targetType, Long targetId, Long pitchId, boolean read, Instant createdAt) {
}
