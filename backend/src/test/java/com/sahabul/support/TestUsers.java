package com.sahabul.support;

import com.sahabul.auth.SessionTokens;
import com.sahabul.entity.Session;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.SessionRepository;
import com.sahabul.repository.UserRepository;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;

/** Testlere kullanıcı ve açık oturum hazırlar. */
@TestComponent
@RequiredArgsConstructor
public class TestUsers {

	/** Her kullanıcı farklı e-posta ve telefon alır; testler birbirinin kaydıyla çakışmaz. */
	private static final AtomicInteger COUNTER = new AtomicInteger();

	private final UserRepository userRepository;

	private final SessionRepository sessionRepository;

	/** Verilen rolde, etkin bir kullanıcı kaydeder. */
	public User create(UserRole role) {
		int number = COUNTER.incrementAndGet();

		User user = new User();
		user.setFullName("Örnek Kişi " + number);
		user.setEmail("kisi" + number + "@example.com");
		// Yöneticinin telefonu olmaz
		if (role != UserRole.ADMIN) {
			user.setPhone(String.format("+90500%07d", number));
		}
		user.setPasswordHash("x");
		user.setRole(role);
		user.setStatus(UserStatus.ACTIVE);
		return userRepository.save(user);
	}

	/** Oturum açar; isteğin Authorization başlığına yazılacak değeri döndürür. */
	public String login(User user) {
		return login(user, Instant.now());
	}

	/** Son kullanım zamanı verilen bir oturum açar. */
	public String login(User user, Instant lastUsedAt) {
		String token = SessionTokens.generate();

		Session session = new Session();
		session.setUser(user);
		session.setTokenHash(SessionTokens.hash(token));
		session.setLastUsedAt(lastUsedAt);
		sessionRepository.save(session);

		return "Bearer " + token;
	}

}
