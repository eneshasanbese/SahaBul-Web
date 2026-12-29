package com.sahabul.config;

import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.UserRepository;
import com.sahabul.util.Emails;
import com.sahabul.validation.ValidEmail;
import com.sahabul.validation.ValidPassword;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Backend açılırken sistemde yönetici yoksa ortam değişkenlerindeki bilgilerle oluşturur. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInitializer implements ApplicationRunner {

	private final UserRepository userRepository;

	private final AdminProperties adminProperties;

	private final PasswordEncoder passwordEncoder;

	private final Validator validator;

	/** Yöneticinin bilgileri de kayıttaki kurallara uyar. */
	private record AdminForm(@ValidEmail String email, @ValidPassword String password) {
	}

	/** Buradan fırlatılan hata backend'in açılmasını durdurur. */
	@Override
	public void run(ApplicationArguments arguments) {
		if (userRepository.existsByRole(UserRole.ADMIN)) {
			return;
		}
		if (adminProperties.email().isBlank() && adminProperties.password().isBlank()) {
			log.warn("ADMIN_EMAIL ve ADMIN_PASSWORD boş; sistem yöneticisi oluşturulmadı");
			return;
		}
		AdminForm form = new AdminForm(adminProperties.email(), adminProperties.password());
		if (!validator.validate(form).isEmpty()) {
			throw new IllegalStateException("ADMIN_EMAIL veya ADMIN_PASSWORD kurallara uymuyor (FR-01, FR-03)");
		}
		String email = Emails.normalize(form.email());
		if (userRepository.existsByEmail(email)) {
			throw new IllegalStateException("ADMIN_EMAIL başka bir hesapta kayıtlı");
		}

		User admin = new User();
		admin.setFullName("admin");
		admin.setEmail(email);
		admin.setPasswordHash(passwordEncoder.encode(form.password()));
		admin.setRole(UserRole.ADMIN);
		admin.setStatus(UserStatus.ACTIVE);
		userRepository.save(admin);
	}

}
