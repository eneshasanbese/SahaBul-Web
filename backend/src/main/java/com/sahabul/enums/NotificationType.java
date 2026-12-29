package com.sahabul.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum NotificationType {

	BOOKING_CONFIRMED(NotificationTargetType.BOOKING),
	BOOKING_CANCELLED(NotificationTargetType.BOOKING),
	REFUND_ISSUED(NotificationTargetType.BOOKING),
	REVIEW_REPLIED(NotificationTargetType.REVIEW),
	JOIN_REQUEST_RECEIVED(NotificationTargetType.AD),
	PARTICIPANT_LEFT(NotificationTargetType.AD),
	JOIN_REQUEST_ACCEPTED(NotificationTargetType.AD),
	JOIN_REQUEST_REJECTED(NotificationTargetType.AD),
	PARTICIPANT_REMOVED(NotificationTargetType.AD),
	AD_CANCELLED(NotificationTargetType.AD),
	NEW_BOOKING(NotificationTargetType.BOOKING),
	BOOKING_CANCELLED_FOR_BUSINESS(NotificationTargetType.BOOKING),
	APPLICATION_DECIDED(NotificationTargetType.BUSINESS),
	NEW_REVIEW(NotificationTargetType.REVIEW);

	/** Bildirime dokununca açılacak kaydın türü. */
	private final NotificationTargetType targetType;

}
