package com.sahabul.service.listener;

import com.sahabul.service.event.NotificationEvent;
import com.sahabul.service.interfaces.INotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Olayı bildirim olarak kaydeder. Kayıt yazılamazsa olayı doğuran işlem de geri alınır. */
@Component
@RequiredArgsConstructor
public class NotificationRecordListener {

	private final INotificationService notificationService;

	/** Aşağıdaki dinleyici transaction yoksa hiç çalışmaz; hata verilmese bildirim sessizce kaybolurdu. */
	@EventListener
	public void requireTransaction(NotificationEvent event) {
		if (!TransactionSynchronizationManager.isActualTransactionActive()) {
			throw new IllegalStateException(event.type() + " olayı transaction dışında yayınlandı");
		}
	}

	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void save(NotificationEvent event) {
		notificationService.save(event);
	}

}
