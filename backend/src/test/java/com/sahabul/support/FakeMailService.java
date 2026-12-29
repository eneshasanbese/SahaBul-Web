package com.sahabul.support;

import com.sahabul.exception.MailDeliveryException;
import com.sahabul.service.interfaces.IMailService;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Setter;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

/** E-postayı göndermez, saklar. {@code @Primary}, asıl e-posta servisinin yerine bunun kullanılmasını sağlar. */
@TestComponent
@Primary
public class FakeMailService implements IMailService {

	public record SentMail(String to, String subject, String text) {
	}

	private final List<SentMail> sentMails = new CopyOnWriteArrayList<>();

	/** {@code true} iken her gönderim hata verir. */
	@Setter
	private volatile boolean failing;

	@Override
	public void send(String to, String subject, String text) {
		if (failing) {
			throw new MailDeliveryException(null);
		}
		sentMails.add(new SentMail(to, subject, text));
	}

	public void reset() {
		sentMails.clear();
		failing = false;
	}

	/** Bu adrese giden e-postaların sayısı. */
	public int countFor(String email) {
		int count = 0;
		for (SentMail mail : sentMails) {
			if (mail.to().equals(email)) {
				count++;
			}
		}
		return count;
	}

	/** Bu adrese giden son e-posta. */
	public SentMail lastFor(String email) {
		SentMail last = null;
		for (SentMail mail : sentMails) {
			if (mail.to().equals(email)) {
				last = mail;
			}
		}
		return last;
	}

	/** Bu adrese giden son e-postadaki 6 haneli kod. */
	public String lastCodeFor(String email) {
		Matcher matcher = Pattern.compile("[0-9]{6}").matcher(lastFor(email).text());
		matcher.find();
		return matcher.group();
	}

}
