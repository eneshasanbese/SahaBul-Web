package com.sahabul.service.impl;

import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.user.UserSummaryResponse;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IAdClosingService;
import com.sahabul.service.interfaces.ISessionService;
import com.sahabul.service.interfaces.IUserAdminService;
import com.sahabul.util.TurkishText;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserAdminServiceImpl implements IUserAdminService {

	private final UserRepository userRepository;

	private final ISessionService sessionService;

	private final IAdClosingService adClosingService;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<UserSummaryResponse> list(String search, PageQuery query) {
		return PageResponse.of(userRepository.search(TurkishText.searchKey(search), TurkishText.emailKey(search),
				query.toPageable()));
	}

	@Override
	@Transactional
	public UserSummaryResponse suspend(Long userId) {
		User user = lock(userId);
		if (user.getSuspendedAt() == null) {
			user.setSuspendedAt(clock.instant());
			sessionService.closeAll(userId);
			adClosingService.playerSuspended(userId);
		}
		return userRepository.findSummary(userId);
	}

	@Override
	@Transactional
	public UserSummaryResponse reactivate(Long userId) {
		lock(userId).setSuspendedAt(null);
		return userRepository.findSummary(userId);
	}

	/** Yönetici hesabı, olmayan kayıt gibi 404 alır. */
	private User lock(Long userId) {
		return userRepository.lockById(userId)
				.filter(user -> user.getRole() != UserRole.ADMIN)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
	}

}
