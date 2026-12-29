package com.sahabul.service.interfaces;

public interface IMailService {

	/**
	 * Düz metin e-posta gönderir. Dış sunucuyu beklediği için transaction bittikten sonra çağrılır.
	 *
	 * @throws com.sahabul.exception.MailDeliveryException gönderilemezse
	 */
	void send(String to, String subject, String text);

}
