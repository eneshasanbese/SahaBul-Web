package com.sahabul.support;

import com.sahabul.exception.MailDeliveryException;
import com.sahabul.service.interfaces.IMailService;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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

	/** Gönderilmesi istenen bütün e-postalar; sonradan hata alanlar da buradadır. */
	private final List<SentMail> requestedMails = new CopyOnWriteArrayList<>();

	/** Yalnız bu adreslere gönderim hata verir. */
	private final Set<String> failingAddresses = ConcurrentHashMap.newKeySet();

	/** {@code true} iken her gönderim hata verir. */
	@Setter
	private volatile boolean failing;

	/** Gönderim bu kapı açılana kadar bekler; sayacı 0 olan kapı açıktır. */
	private volatile CountDownLatch gate = new CountDownLatch(0);

	@Override
	public void send(String to, String subject, String text) {
		requestedMails.add(new SentMail(to, subject, text));
		waitForGate();
		if (failing || failingAddresses.contains(to)) {
			throw new MailDeliveryException(null);
		}
		sentMails.add(new SentMail(to, subject, text));
	}

	public void reset() {
		release();
		sentMails.clear();
		requestedMails.clear();
		failingAddresses.clear();
		failing = false;
	}

	public void failFor(String email) {
		failingAddresses.add(email);
	}

	/** {@link #release} çağrılana kadar gönderimleri bekletir. */
	public void hold() {
		gate = new CountDownLatch(1);
	}

	public void release() {
		gate.countDown();
	}

	public int requestedCount() {
		return requestedMails.size();
	}

	/** Bu adrese gönderilmesi istenen son koddur; e-posta "gitmedi" sayılsa da bulunur. */
	public String lastRequestedCodeFor(String email) {
		String code = null;
		for (SentMail mail : requestedMails) {
			if (mail.to().equals(email)) {
				code = codeIn(mail);
			}
		}
		return code;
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

	/** Bu adrese giden son e-postadaki 6 haneli kod; metindeki başka bir sayıyla karışmaz. */
	public String lastCodeFor(String email) {
		return codeIn(lastFor(email));
	}

	private String codeIn(SentMail mail) {
		Matcher matcher = Pattern.compile("kodun: ([0-9]{6})").matcher(mail.text());
		matcher.find();
		return matcher.group(1);
	}

	private void waitForGate() {
		try {
			gate.await(20, TimeUnit.SECONDS);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		}
	}

}
