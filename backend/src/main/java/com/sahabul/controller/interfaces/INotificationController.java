package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.notification.DeviceTokenRequest;
import com.sahabul.dto.notification.NotificationResponse;
import com.sahabul.dto.notification.UnreadCountResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface INotificationController {

	@GetMapping("/api/notifications")
	PageResponse<NotificationResponse> list(@AuthenticationPrincipal CurrentUser currentUser, @Valid PageQuery query);

	@GetMapping("/api/notifications/unread-count")
	UnreadCountResponse countUnread(@AuthenticationPrincipal CurrentUser currentUser);

	@PostMapping("/api/notifications/{id}/read")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void markAsRead(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/notifications/read-all")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void markAllAsRead(@AuthenticationPrincipal CurrentUser currentUser);

	/** Telefonun FCM anahtarını, isteği gönderen oturuma yazar. */
	@PutMapping("/api/notifications/device-token")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void setDeviceToken(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid @RequestBody DeviceTokenRequest request);

}
