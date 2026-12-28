package com.sahabul.support;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.ForbiddenException;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.UserRepository;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.data.domain.Pageable;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** {@code @TestComponent}, bu adreslerin kendiliğinden bütün testlere eklenmesini önler; isteyen test {@code @Import} ile alır. */
@TestComponent
@RestController
@RequiredArgsConstructor
public class TestControllerImpl implements ITestController {

	private final UserRepository userRepository;

	@Override
	public Map<String, Object> open(CurrentUser user) {
		if (user == null) {
			return Map.of("signedIn", false);
		}
		return Map.of("signedIn", true, "userId", user.userId(), "role", user.role());
	}

	@Override
	public Map<String, Object> player(CurrentUser user, FormRequest request) {
		return Map.of("userId", user.userId());
	}

	@Override
	public Map<String, Object> form(FormRequest request) {
		return Map.of("name", request.name());
	}

	@Override
	public Map<String, Object> page(PageQuery query) {
		Pageable pageable = query.toPageable();
		return Map.of("page", pageable.getPageNumber(), "size", pageable.getPageSize());
	}

	@Override
	public Map<String, Object> number(int value) {
		return Map.of("value", value);
	}

	@Override
	public Map<String, Object> saveUser(UserRequest request) {
		User user = new User();
		user.setFullName("Örnek Kişi");
		user.setEmail(request.email());
		user.setPhone(request.phone());
		user.setPasswordHash("x");
		user.setRole(UserRole.PLAYER);
		user.setStatus(UserStatus.ACTIVE);
		userRepository.save(user);
		return Map.of("userId", user.getId());
	}

	@Override
	public Map<String, Object> error(String name) throws Exception {
		switch (name) {
			case "forbidden":
				throw new ForbiddenException(ErrorCode.ACCESS_DENIED);
			case "not-found":
				throw new NotFoundException(ErrorCode.NOT_FOUND);
			case "business-rule":
				throw new BusinessRuleException(ErrorCode.CONFLICT);
			case "two-fields":
				throw new ConflictException(ErrorCode.CONFLICT)
						.withField("email", "Bu e-posta kayıtlı.")
						.withField("phone", "Bu telefon kayıtlı.");
			case "extra-data":
				throw new ConflictException(ErrorCode.CONFLICT).with("bookingIds", List.of(7, 8));
			case "file-too-large":
				throw new MaxUploadSizeExceededException(1);
			case "method-not-allowed":
				throw new HttpRequestMethodNotSupportedException("GET");
			default:
				throw new IllegalStateException("gizli ayrıntı");
		}
	}

}
