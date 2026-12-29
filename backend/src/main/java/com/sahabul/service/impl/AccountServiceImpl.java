package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.account.AccountResponse;
import com.sahabul.dto.account.ChangeNameRequest;
import com.sahabul.dto.account.ChangePasswordRequest;
import com.sahabul.dto.account.ChangePhoneRequest;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements IAccountService {

	private final UserRepository userRepository;

	private final BusinessRepository businessRepository;

	private final PasswordEncoder passwordEncoder;

	@Override
	@Transactional(readOnly = true)
	public AccountResponse get(CurrentUser currentUser) {
		User user = userRepository.findById(currentUser.userId()).orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		return toResponse(user);
	}

	@Override
	@Transactional
	public AccountResponse changeName(CurrentUser currentUser, ChangeNameRequest request) {
		User user = lock(currentUser);
		user.setFullName(request.fullName().trim());
		return toResponse(user);
	}

	@Override
	@Transactional
	public AccountResponse changePhone(CurrentUser currentUser, ChangePhoneRequest request) {
		User user = lock(currentUser);
		if (userRepository.isPhoneTaken(request.phone(), user.getId())) {
			throw new ConflictException(ErrorCode.PHONE_ALREADY_REGISTERED);
		}
		user.setPhone(request.phone());
		return toResponse(user);
	}

	@Override
	@Transactional
	public void changePassword(CurrentUser currentUser, ChangePasswordRequest request) {
		User user = lock(currentUser);
		if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
			throw new BusinessRuleException(ErrorCode.WRONG_CURRENT_PASSWORD);
		}
		user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
	}

	@Override
	public AccountResponse toResponse(User user) {
		boolean businessApproved = user.getRole() == UserRole.OWNER
				&& businessRepository.existsByOwnerIdAndStatus(user.getId(), BusinessStatus.APPROVED);
		return new AccountResponse(user.getFullName(), user.getEmail(), user.getPhone(), user.getRole(),
				businessApproved);
	}

	/**
	 * Hibernate kaydederken bütün alanları yazar. Kullanıcı kilitlenmeden okunsaydı, o sırada verilen
	 * askı eski değerle silinirdi.
	 */
	private User lock(CurrentUser currentUser) {
		return userRepository.lockById(currentUser.userId()).orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
	}

}
