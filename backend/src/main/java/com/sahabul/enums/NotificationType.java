package com.sahabul.enums;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;

@Getter
public enum NotificationType {

	BOOKING_CONFIRMED(NotificationTargetType.BOOKING, UserRole.PLAYER),
	BOOKING_CANCELLED(NotificationTargetType.BOOKING, UserRole.PLAYER),
	REFUND_ISSUED(NotificationTargetType.BOOKING, UserRole.PLAYER),
	REVIEW_REPLIED(NotificationTargetType.REVIEW, UserRole.PLAYER),
	JOIN_REQUEST_RECEIVED(NotificationTargetType.AD, UserRole.PLAYER),
	PARTICIPANT_LEFT(NotificationTargetType.AD, UserRole.PLAYER),
	JOIN_REQUEST_ACCEPTED(NotificationTargetType.AD, UserRole.PLAYER),
	JOIN_REQUEST_REJECTED(NotificationTargetType.AD, UserRole.PLAYER),
	PARTICIPANT_REMOVED(NotificationTargetType.AD, UserRole.PLAYER),
	AD_CANCELLED(NotificationTargetType.AD, UserRole.PLAYER),
	NEW_BOOKING(NotificationTargetType.BOOKING, UserRole.OWNER, UserRole.EMPLOYEE),
	BOOKING_CANCELLED_FOR_BUSINESS(NotificationTargetType.BOOKING, UserRole.OWNER, UserRole.EMPLOYEE),
	APPLICATION_DECIDED(NotificationTargetType.BUSINESS, UserRole.OWNER),
	NEW_REVIEW(NotificationTargetType.REVIEW, UserRole.OWNER);

	/** Bildirime dokununca açılacak kaydın türü. */
	private final NotificationTargetType targetType;

	/** Bildirimi alan roller. Rolü değişen kişi yalnız şimdiki rolünün bildirimlerini görür (FR-57). */
	private final List<UserRole> roles;

	NotificationType(NotificationTargetType targetType, UserRole... roles) {
		this.targetType = targetType;
		this.roles = List.of(roles);
	}

	/** Bu roldeki kişinin aldığı türler. */
	public static List<NotificationType> of(UserRole role) {
		List<NotificationType> types = new ArrayList<>();
		for (NotificationType type : values()) {
			if (type.roles.contains(role)) {
				types.add(type);
			}
		}
		return types;
	}

}
