package com.sahabul.integration.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Session;
import com.sahabul.entity.User;
import com.sahabul.entity.VerificationCode;
import com.sahabul.enums.CodePurpose;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.SessionRepository;
import com.sahabul.repository.VerificationCodeRepository;
import com.sahabul.scheduler.CleanupTask;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/** Zamanlanmış temizliği beklemeden, doğrudan çağırarak dener. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class})
@SpringBootTest
@Transactional
class CleanupTaskTest {

	@Autowired
	private CleanupTask cleanupTask;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private SessionRepository sessionRepository;

	@Autowired
	private VerificationCodeRepository codeRepository;

	@Test
	@DisplayName("30 günden uzun süredir kullanılmayan oturum silinir, diğerleri kalır (FR-06)")
	void deletesIdleSessions() {
		User player = testUsers.create(UserRole.PLAYER);
		Instant recentUse = Instant.now().minus(Duration.ofDays(29));
		testUsers.login(player, recentUse);
		testUsers.login(player, Instant.now().minus(Duration.ofDays(31)));

		cleanupTask.run();

		List<Session> sessions = sessionRepository.findAll();
		assertThat(sessions).hasSize(1);
		assertThat(sessions.getFirst().getLastUsedAt()).isEqualTo(recentUse);
	}

	@Test
	@DisplayName("Süresi geçmiş kod silinir, geçerli kod kalır (FR-04)")
	void deletesExpiredCodes() {
		User player = testUsers.create(UserRole.PLAYER);
		saveCode(player, CodePurpose.EMAIL_VERIFICATION, Instant.now().minus(Duration.ofMinutes(1)));
		saveCode(player, CodePurpose.PASSWORD_RESET, Instant.now().plus(Duration.ofMinutes(1)));

		cleanupTask.run();

		List<VerificationCode> codes = codeRepository.findAll();
		assertThat(codes).hasSize(1);
		assertThat(codes.getFirst().getPurpose()).isEqualTo(CodePurpose.PASSWORD_RESET);
	}

	// Yardımcılar

	private void saveCode(User user, CodePurpose purpose, Instant expiresAt) {
		VerificationCode code = new VerificationCode();
		code.setUser(user);
		code.setPurpose(purpose);
		code.setCodeHash("x");
		code.setExpiresAt(expiresAt);
		codeRepository.save(code);
	}

}
