package com.sahabul.scheduler;

import com.sahabul.config.SessionProperties;
import com.sahabul.repository.SessionRepository;
import com.sahabul.repository.VerificationCodeRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Artık işe yaramayan kayıtları siler. Süresi geçmiş oturum ve kod zaten kabul edilmez; bu görev
 * çalışmasa da kurallar doğru işler.
 */
@Component
@RequiredArgsConstructor
public class CleanupTask {

	private final SessionRepository sessionRepository;

	private final VerificationCodeRepository codeRepository;

	private final SessionProperties sessionProperties;

	private final Clock clock;

	/** Açılıştan 1 dakika sonra, ardından 24 saatte bir çalışır. */
	@Scheduled(initialDelay = 1, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
	@Transactional
	public void run() {
		Instant now = clock.instant();
		sessionRepository.deleteUnusedSince(now.minus(Duration.ofDays(sessionProperties.idleDays())));
		codeRepository.deleteExpired(now);
	}

}
