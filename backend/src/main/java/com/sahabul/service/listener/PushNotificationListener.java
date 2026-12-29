package com.sahabul.service.listener;

import com.sahabul.service.event.NotificationEvent;
import com.sahabul.service.interfaces.INotificationService;
import com.sahabul.service.interfaces.IPushSender;
import com.sahabul.service.interfaces.IPushSender.Push;
import com.sahabul.service.interfaces.ISessionService;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * İşlem bittikten sonra, arka planda alıcıların telefonlarına bildirim gönderir.
 * Metodun tamamı tek transaction değildir: FCM beklenirken veritabanı bağlantısı tutulmaz.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PushNotificationListener {

	private final INotificationService notificationService;

	private final IPushSender pushSender;

	private final ISessionService sessionService;

	@Async("applicationTaskExecutor")
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void push(NotificationEvent event) {
		try {
			List<Push> pushes = notificationService.preparePushes(event);
			if (pushes.isEmpty()) {
				return;
			}
			Set<String> unregisteredTokens = pushSender.send(pushes);
			if (!unregisteredTokens.isEmpty()) {
				sessionService.clearDeviceTokens(unregisteredTokens);
			}
		} catch (RuntimeException exception) {
			log.error("{} için telefon bildirimi gönderilemedi", event.type(), exception);
		}
	}

}
