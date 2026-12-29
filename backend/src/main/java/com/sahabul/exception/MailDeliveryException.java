package com.sahabul.exception;

/** E-posta gönderilemedi. Kullanıcıya ne söyleneceğine e-postayı gönderten service karar verir. */
public class MailDeliveryException extends RuntimeException {

	public MailDeliveryException(Throwable cause) {
		super("E-posta gönderilemedi", cause);
	}

}
