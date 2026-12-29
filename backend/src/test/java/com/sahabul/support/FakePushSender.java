package com.sahabul.support;

import com.sahabul.service.interfaces.IPushSender;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Telefon bildirimini göndermez, saklar. {@code @Primary}, Firebase'in yerine bunun kullanılmasını sağlar. */
@TestComponent
@Primary
public class FakePushSender implements IPushSender {

	private final List<Push> sentPushes = new CopyOnWriteArrayList<>();

	private final Set<String> unregisteredTokens = ConcurrentHashMap.newKeySet();

	/** {@code true} iken her gönderim hata verir. */
	@Setter
	private volatile boolean failing;

	/** Son gönderim, açık bir veritabanı işleminin içinden mi yapıldı? */
	@Getter
	private volatile boolean calledInTransaction;

	/** Gönderim bu kapı açılana kadar bekler; sayacı 0 olan kapı açıktır. */
	private volatile CountDownLatch gate = new CountDownLatch(0);

	@Override
	public Set<String> send(List<Push> pushes) {
		waitForGate();
		calledInTransaction = TransactionSynchronizationManager.isActualTransactionActive();
		sentPushes.addAll(pushes);
		if (failing) {
			throw new IllegalStateException("FCM'ye ulaşılamadı");
		}

		Set<String> unregistered = new HashSet<>();
		for (Push push : pushes) {
			if (unregisteredTokens.contains(push.token())) {
				unregistered.add(push.token());
			}
		}
		return unregistered;
	}

	public void reset() {
		release();
		sentPushes.clear();
		unregisteredTokens.clear();
		failing = false;
	}

	/** {@link #release} çağrılana kadar gönderimleri bekletir. */
	public void hold() {
		gate = new CountDownLatch(1);
	}

	public void release() {
		gate.countDown();
	}

	/** FCM bundan sonra bu anahtara "artık geçersiz" der. */
	public void unregister(String token) {
		unregisteredTokens.add(token);
	}

	public List<Push> sentPushes() {
		return List.copyOf(sentPushes);
	}

	/** Bildirim giden telefonların anahtarları. */
	public List<String> sentTokens() {
		return sentPushes.stream().map(Push::token).toList();
	}

	private void waitForGate() {
		try {
			gate.await(5, TimeUnit.SECONDS);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		}
	}

}
