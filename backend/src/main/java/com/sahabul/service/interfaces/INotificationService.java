package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.notification.NotificationResponse;
import com.sahabul.dto.notification.UnreadCountResponse;
import com.sahabul.service.event.NotificationEvent;
import com.sahabul.service.interfaces.IPushSender.Push;
import java.util.List;

/** İlk iki metodu yalnız dinleyiciler çağırır; bildirim doğuran service'ler olay yayınlar. */
public interface INotificationService {

	/** Olayın her alıcısına bir bildirim kaydeder. */
	void save(NotificationEvent event);

	/** Olayın alıcılarının telefonlarına gidecek bildirimler; kayıtlardan sonra çağrılır. */
	List<Push> preparePushes(NotificationEvent event);

	PageResponse<NotificationResponse> list(CurrentUser currentUser, PageQuery query);

	UnreadCountResponse countUnread(CurrentUser currentUser);

	void markAsRead(CurrentUser currentUser, Long notificationId);

	void markAllAsRead(CurrentUser currentUser);

}
