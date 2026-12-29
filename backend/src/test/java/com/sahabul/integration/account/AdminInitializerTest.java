package com.sahabul.integration.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sahabul.config.AdminInitializer;
import com.sahabul.config.AdminProperties;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/** Backend açılırken çalışan kodu, farklı ADMIN_EMAIL ve ADMIN_PASSWORD değerleriyle dener. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class})
@SpringBootTest
@Transactional
class AdminInitializerTest {

	private static final String EMAIL = "yonetici@example.com";

	private static final String PASSWORD = "yonetici1";

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private Validator validator;

	@Autowired
	private TestUsers testUsers;

	@Test
	@DisplayName("İlk yönetici, verilen e-posta ve parolayla oluşur (FR-02)")
	void createsAdmin() {
		startWith(" Yonetici@Example.com ", PASSWORD);

		User admin = findAdmins().getFirst();
		assertThat(admin.getEmail()).isEqualTo(EMAIL);
		assertThat(admin.getFullName()).isEqualTo("admin");
		assertThat(admin.getPhone()).isNull();
		assertThat(admin.getStatus()).isEqualTo(UserStatus.ACTIVE);
		assertThat(passwordEncoder.matches(PASSWORD, admin.getPasswordHash())).isTrue();
	}

	@Test
	@DisplayName("Değerler boşsa yönetici oluşmaz, backend yine açılır (FR-02)")
	void createsNothingWhenEmpty() {
		startWith("", "");

		assertThat(findAdmins()).isEmpty();
	}

	@Test
	@DisplayName("Parola kurallara uymuyorsa backend açılmaz (FR-03)")
	void rejectsInvalidPassword() {
		assertThrows(IllegalStateException.class, () -> startWith(EMAIL, "kisa"));
	}

	@Test
	@DisplayName("E-posta geçersizse backend açılmaz (FR-01)")
	void rejectsInvalidEmail() {
		// Render'da değişken tanımlanmazsa değer yerine adı gelir
		assertThrows(IllegalStateException.class, () -> startWith("${ADMIN_EMAIL}", PASSWORD));
	}

	@Test
	@DisplayName("Yalnız biri doluysa backend açılmaz (FR-02)")
	void rejectsMissingPassword() {
		assertThrows(IllegalStateException.class, () -> startWith(EMAIL, ""));
	}

	@Test
	@DisplayName("E-posta başka bir hesaptaysa backend açılmaz (FR-01)")
	void rejectsEmailOfOtherAccount() {
		User player = testUsers.create(UserRole.PLAYER);

		assertThrows(IllegalStateException.class, () -> startWith(player.getEmail(), PASSWORD));
	}

	@Test
	@DisplayName("Yönetici varken değerler değişse de yenisi oluşmaz ve var olan değişmez (FR-02)")
	void keepsExistingAdmin() {
		startWith(EMAIL, PASSWORD);
		startWith("baska@example.com", "baskaparola1");

		List<User> admins = findAdmins();
		assertThat(admins).hasSize(1);
		assertThat(admins.getFirst().getEmail()).isEqualTo(EMAIL);
		assertThat(passwordEncoder.matches(PASSWORD, admins.getFirst().getPasswordHash())).isTrue();
	}

	// Yardımcılar

	/** Backend'in bu değerlerle açılışını taklit eder. */
	private void startWith(String email, String password) {
		AdminProperties properties = new AdminProperties(email, password);
		new AdminInitializer(userRepository, properties, passwordEncoder, validator).run(null);
	}

	private List<User> findAdmins() {
		List<User> admins = new ArrayList<>();
		for (User user : userRepository.findAll()) {
			if (user.getRole() == UserRole.ADMIN) {
				admins.add(user);
			}
		}
		return admins;
	}

}
