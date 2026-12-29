package com.sahabul.service.interfaces;

import java.util.List;
import java.util.Map;
import java.util.Set;

public interface IPushSender {

	/** Tek telefona gidecek bildirim; {@code data}, dokununca hangi ekranın açılacağını söyler. */
	record Push(String token, String title, String body, Map<String, String> data) {
	}

	/** Bildirimleri gönderir; artık geçersiz olan telefon anahtarlarını döndürür. */
	Set<String> send(List<Push> pushes);

}
