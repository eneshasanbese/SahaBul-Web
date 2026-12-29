package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.util.List;

/** Yönetici işletme başvurusunu onayladı veya reddetti (FR-58). */
public record ApplicationDecidedEvent(Long businessId, Long ownerId, String businessName, boolean approved)
		implements NotificationEvent {

	@Override
	public NotificationType type() {
		return NotificationType.APPLICATION_DECIDED;
	}

	@Override
	public List<Long> recipientIds() {
		return List.of(ownerId);
	}

	@Override
	public Long targetId() {
		return businessId;
	}

	@Override
	public String title() {
		return approved ? "İşletmen onaylandı" : "Başvurun reddedildi";
	}

	@Override
	public String body() {
		return approved ? businessName : "Gerekçeyi görmek için dokun.";
	}

}
