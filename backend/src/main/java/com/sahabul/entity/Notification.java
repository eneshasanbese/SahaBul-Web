package com.sahabul.entity;

import com.sahabul.enums.NotificationTargetType;
import com.sahabul.enums.NotificationType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
public class Notification extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private User user;

	@Enumerated(EnumType.STRING)
	private NotificationType type;

	private String title;

	private String body;

	@Enumerated(EnumType.STRING)
	private NotificationTargetType targetType;

	private Long targetId;

	private Instant readAt;

}
