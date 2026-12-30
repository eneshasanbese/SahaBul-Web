package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.config.SessionProperties;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.notification.NotificationResponse;
import com.sahabul.dto.notification.UnreadCountResponse;
import com.sahabul.entity.Notification;
import com.sahabul.enums.NotificationTargetType;
import com.sahabul.enums.NotificationType;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.EmployeeRepository;
import com.sahabul.repository.NotificationRepository;
import com.sahabul.repository.NotificationRepository.NewestNotification;
import com.sahabul.repository.NotificationRepository.ReviewPitch;
import com.sahabul.repository.SessionRepository;
import com.sahabul.repository.SessionRepository.PushTarget;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.event.NotificationEvent;
import com.sahabul.service.interfaces.INotificationService;
import com.sahabul.service.interfaces.IPushSender.Push;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements INotificationService {

	private final NotificationRepository notificationRepository;

	private final SessionRepository sessionRepository;

	private final UserRepository userRepository;

	private final EmployeeRepository employeeRepository;

	private final SessionProperties sessionProperties;

	private final Clock clock;

	// Olaydan sonra

	/** {@code MANDATORY}: bildirim, onu doğuran işlemle birlikte kaydedilir veya birlikte geri alınır. */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void save(NotificationEvent event) {
		Instant now = clock.instant();
		// Küme: listede iki kez geçen kişiye tek bildirim yazılır
		for (Long recipientId : new LinkedHashSet<>(event.recipientIds())) {
			Notification notification = new Notification();
			notification.setUser(userRepository.getReferenceById(recipientId));
			notification.setType(event.type());
			notification.setTitle(event.title());
			notification.setBody(event.body());
			notification.setTargetType(event.type().getTargetType());
			notification.setTargetId(event.targetId());
			notification.setCreatedAt(now);
			notificationRepository.save(notification);
		}
	}

	@Override
	@Transactional(readOnly = true)
	public List<Push> preparePushes(NotificationEvent event) {
		Instant idleLimit = clock.instant().minus(Duration.ofDays(sessionProperties.idleDays()));
		List<PushTarget> targets = sessionRepository.findPushTargets(event.recipientIds(), event.type().getRoles(),
				idleLimit);
		if (targets.isEmpty()) {
			return List.of();
		}

		Map<Long, Long> notificationIds = new HashMap<>();
		for (NewestNotification newest : notificationRepository.findNewest(event.recipientIds(), event.type(),
				event.targetId())) {
			notificationIds.put(newest.getUserId(), newest.getNotificationId());
		}

		Map<String, String> commonData = new HashMap<>();
		commonData.put("targetType", event.type().getTargetType().name());
		commonData.put("targetId", event.targetId().toString());
		if (event.type().getTargetType() == NotificationTargetType.REVIEW) {
			commonData.put("pitchId", findPitchIds(List.of(event.targetId())).get(event.targetId()).toString());
		}

		List<Push> pushes = new ArrayList<>();
		for (PushTarget target : targets) {
			Map<String, String> data = new HashMap<>(commonData);
			data.put("notificationId", notificationIds.get(target.getUserId()).toString());
			pushes.add(new Push(target.getFcmToken(), event.title(), event.body(), data));
		}
		return pushes;
	}

	// Bildirimler ekranı

	@Override
	@Transactional(readOnly = true)
	public PageResponse<NotificationResponse> list(CurrentUser currentUser, PageQuery query) {
		Page<Notification> notifications = notificationRepository.findVisible(currentUser.userId(),
				NotificationType.of(currentUser.role()), visibleSince(currentUser), query.toPageable());

		List<Long> reviewIds = new ArrayList<>();
		for (Notification notification : notifications) {
			if (notification.getTargetType() == NotificationTargetType.REVIEW) {
				reviewIds.add(notification.getTargetId());
			}
		}
		Map<Long, Long> pitchIds = findPitchIds(reviewIds);

		return PageResponse.of(notifications.map(notification -> toResponse(notification, pitchIds)));
	}

	@Override
	@Transactional(readOnly = true)
	public UnreadCountResponse countUnread(CurrentUser currentUser) {
		return new UnreadCountResponse(notificationRepository.countUnread(currentUser.userId(),
				NotificationType.of(currentUser.role()), visibleSince(currentUser)));
	}

	@Override
	@Transactional
	public void markAsRead(CurrentUser currentUser, Long notificationId) {
		int updatedRows = notificationRepository.markAsRead(notificationId, currentUser.userId(), clock.instant());
		if (updatedRows == 0) {
			throw new NotFoundException(ErrorCode.NOT_FOUND);
		}
	}

	@Override
	@Transactional
	public void markAllAsRead(CurrentUser currentUser) {
		notificationRepository.markAllAsRead(currentUser.userId(), NotificationType.of(currentUser.role()),
				visibleSince(currentUser), clock.instant());
	}

	/** Çalışan yalnız şimdiki işine başladıktan sonraki bildirimleri görür; önceki işletmeninkileri görmez (FR-57). */
	private Instant visibleSince(CurrentUser currentUser) {
		if (currentUser.role() != UserRole.EMPLOYEE) {
			return Instant.EPOCH;
		}
		return employeeRepository.findCurrentStart(currentUser.userId()).orElse(Instant.EPOCH);
	}

	/** Yorumun kimliğinden sahanın kimliğine; yorumların hepsi tek sorguda okunur. */
	private Map<Long, Long> findPitchIds(List<Long> reviewIds) {
		Map<Long, Long> pitchIds = new HashMap<>();
		if (reviewIds.isEmpty()) {
			return pitchIds;
		}
		for (ReviewPitch reviewPitch : notificationRepository.findPitchesOfReviews(reviewIds)) {
			pitchIds.put(reviewPitch.getReviewId(), reviewPitch.getPitchId());
		}
		return pitchIds;
	}

	private NotificationResponse toResponse(Notification notification, Map<Long, Long> pitchIds) {
		// Yorumun numarası başka bir kaydınkiyle aynı olabilir; saha yalnız yorum bildiriminde aranır
		boolean review = notification.getTargetType() == NotificationTargetType.REVIEW;
		Long pitchId = review ? pitchIds.get(notification.getTargetId()) : null;
		return new NotificationResponse(notification.getId(), notification.getType(), notification.getTitle(),
				notification.getBody(), notification.getTargetType(), notification.getTargetId(), pitchId,
				notification.getReadAt() != null, notification.getCreatedAt());
	}

}
