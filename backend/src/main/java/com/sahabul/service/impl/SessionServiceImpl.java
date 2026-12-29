package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.auth.SessionTokens;
import com.sahabul.config.SessionProperties;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.entity.Session;
import com.sahabul.entity.User;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.SessionRepository;
import com.sahabul.service.interfaces.IAccountService;
import com.sahabul.service.interfaces.ISessionService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SessionServiceImpl implements ISessionService {

	/** Son kullanım zamanı her istekte değil, en çok bu aralıkla yazılır. */
	private static final Duration REFRESH_INTERVAL = Duration.ofHours(1);

	private final SessionRepository sessionRepository;

	private final SessionProperties sessionProperties;

	private final IAccountService accountService;

	private final Clock clock;

	@Override
	@Transactional
	public Optional<CurrentUser> authenticate(String token) {
		Instant now = clock.instant();
		Optional<Session> found = sessionRepository.findWithUserByTokenHash(SessionTokens.hash(token));
		if (found.isEmpty() || !isValid(found.get(), now)) {
			return Optional.empty();
		}

		Session session = found.get();
		if (session.getLastUsedAt().isBefore(now.minus(REFRESH_INTERVAL))) {
			sessionRepository.updateLastUsedAt(session.getId(), now);
		}

		User user = session.getUser();
		return Optional.of(new CurrentUser(session.getId(), user.getId(), user.getRole()));
	}

	@Override
	@Transactional
	public SessionResponse open(User user) {
		String token = SessionTokens.generate();

		Session session = new Session();
		session.setUser(user);
		session.setTokenHash(SessionTokens.hash(token));
		session.setLastUsedAt(clock.instant());
		sessionRepository.save(session);

		return new SessionResponse(token, accountService.toResponse(user));
	}

	@Override
	@Transactional
	public void close(Long sessionId) {
		sessionRepository.deleteOne(sessionId);
	}

	@Override
	@Transactional
	public void closeAll(Long userId) {
		sessionRepository.deleteAllOfUser(userId);
	}

	@Override
	@Transactional
	public void setDeviceToken(Long sessionId, String token) {
		sessionRepository.clearFcmTokens(List.of(token));
		sessionRepository.updateFcmToken(sessionId, token);
	}

	@Override
	@Transactional
	public void clearDeviceTokens(Collection<String> tokens) {
		sessionRepository.clearFcmTokens(tokens);
	}

	private boolean isValid(Session session, Instant now) {
		Instant idleLimit = now.minus(Duration.ofDays(sessionProperties.idleDays()));
		User user = session.getUser();
		return session.getLastUsedAt().isAfter(idleLimit)
				&& user.getStatus() == UserStatus.ACTIVE
				&& user.getSuspendedAt() == null;
	}

}
