package com.sahabul.service.event;

import com.sahabul.enums.NotificationType;
import java.util.Collection;

/**
 * Bildirim doğuran olay. Service bunu veritabanı işleminin içinde yayınlar; kaydı ve telefona gönderimi
 * {@code service/listener/} altındaki dinleyiciler yapar. Olay entity değil, yalnız kimlik ve düz değer taşır.
 */
public interface NotificationEvent {

	NotificationType type();

	/** Bildirimi alacak kullanıcılar. */
	Collection<Long> recipientIds();

	/** Dokununca açılacak kayıt; hangi tabloda olduğu {@link NotificationType#getTargetType()} ile bilinir. */
	Long targetId();

	String title();

	String body();

}
