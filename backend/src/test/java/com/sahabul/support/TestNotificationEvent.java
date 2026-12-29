package com.sahabul.support;

import com.sahabul.enums.NotificationType;
import com.sahabul.service.event.NotificationEvent;
import java.util.List;

/** Testlerin yayınladığı olay; uygulamanın kendi olaylarını sonraki modüller ekler. */
public record TestNotificationEvent(NotificationType type, List<Long> recipientIds, Long targetId, String title,
		String body) implements NotificationEvent {
}
