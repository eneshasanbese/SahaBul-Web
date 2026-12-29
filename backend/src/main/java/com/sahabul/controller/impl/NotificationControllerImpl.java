package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.INotificationController;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.notification.DeviceTokenRequest;
import com.sahabul.dto.notification.NotificationResponse;
import com.sahabul.dto.notification.UnreadCountResponse;
import com.sahabul.service.interfaces.INotificationService;
import com.sahabul.service.interfaces.ISessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class NotificationControllerImpl implements INotificationController {

	private final INotificationService notificationService;

	private final ISessionService sessionService;

	@Override
	public PageResponse<NotificationResponse> list(CurrentUser currentUser, PageQuery query) {
		return notificationService.list(currentUser, query);
	}

	@Override
	public UnreadCountResponse countUnread(CurrentUser currentUser) {
		return notificationService.countUnread(currentUser);
	}

	@Override
	public void markAsRead(CurrentUser currentUser, Long id) {
		notificationService.markAsRead(currentUser, id);
	}

	@Override
	public void markAllAsRead(CurrentUser currentUser) {
		notificationService.markAllAsRead(currentUser);
	}

	@Override
	public void setDeviceToken(CurrentUser currentUser, DeviceTokenRequest request) {
		sessionService.setDeviceToken(currentUser.sessionId(), request.token());
	}

}
