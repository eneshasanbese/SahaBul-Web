package com.sahabul.integration.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.CodePurpose;
import com.sahabul.enums.ComplaintReason;
import com.sahabul.enums.ComplaintResult;
import com.sahabul.enums.DeclineReason;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.NotificationTargetType;
import com.sahabul.enums.NotificationType;
import com.sahabul.enums.PaymentStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManager;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Bir enum'un değerleri iki yerde yazılıdır: Java sınıfında ve sütunun CHECK kısıtında.
 * Biri değişip diğeri unutulursa bu testler başarısız olur.
 */
@Tag("integration")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class EnumConstraintTest {

	@Autowired
	private EntityManager entityManager;

	/** Entity kullanmadan, doğrudan SQL çalıştırır. */
	@Autowired
	private JdbcTemplate jdbcTemplate;

	/** Aşağıdaki test her satır için bir kez çalışır: kısıtın adı ve Java'daki değerler. */
	static List<Arguments> enumColumns() {
		return List.of(
				Arguments.of("ck_users_role", UserRole.values()),
				Arguments.of("ck_users_status", UserStatus.values()),
				Arguments.of("ck_verification_codes_purpose", CodePurpose.values()),
				Arguments.of("ck_businesses_status", BusinessStatus.values()),
				Arguments.of("ck_bookings_source", BookingSource.values()),
				Arguments.of("ck_bookings_status", BookingStatus.values()),
				Arguments.of("ck_bookings_cancelled_by_role", UserRole.values()),
				Arguments.of("ck_payments_status", PaymentStatus.values()),
				Arguments.of("ck_payments_decline_reason", DeclineReason.values()),
				Arguments.of("ck_player_ads_status", AdStatus.values()),
				Arguments.of("ck_player_ads_close_reason", AdCloseReason.values()),
				Arguments.of("ck_ad_positions_position", PlayerPosition.values()),
				Arguments.of("ck_ad_positions_level", PlayerLevel.values()),
				Arguments.of("ck_join_requests_status", JoinRequestStatus.values()),
				Arguments.of("ck_complaints_reason", ComplaintReason.values()),
				Arguments.of("ck_complaints_result", ComplaintResult.values()),
				Arguments.of("ck_notifications_type", NotificationType.values()),
				Arguments.of("ck_notifications_target_type", NotificationTargetType.values()));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("enumColumns")
	@DisplayName("Java'daki enum değerleri veritabanındakilerle aynıdır")
	void javaValuesMatchDatabaseValues(String constraintName, Enum<?>[] javaEnum) {
		List<String> javaValues = new ArrayList<>();
		for (Enum<?> value : javaEnum) {
			javaValues.add(value.name());
		}

		List<String> databaseValues = databaseValues(constraintName);

		assertThat(databaseValues).containsExactlyInAnyOrderElementsOf(javaValues);
	}

	@Test
	@DisplayName("Doğrulama kodunda bekleyen rol yalnız oyuncu veya işletme sahibi olabilir")
	void pendingRoleAcceptsOnlyPlayerAndOwner() {
		// UserRole'de dört rol vardır, bu sütun ikisini kabul eder; bu yüzden yukarıdaki listede yoktur
		String constraintName = "ck_verification_codes_pending_role";

		List<String> databaseValues = databaseValues(constraintName);

		assertThat(databaseValues).containsExactlyInAnyOrder("PLAYER", "OWNER");
	}

	@Test
	@DisplayName("Entity'lerdeki enum alanları, bu sınıfta sınanan 19 alandır")
	void everyEnumFieldIsTested() {
		List<String> enumFields = new ArrayList<>();

		// Bütün entity'lerin alanları gezilir, türü enum olanlar listeye yazılır
		for (EntityType<?> entity : entityManager.getMetamodel().getEntities()) {
			for (Attribute<?, ?> field : entity.getAttributes()) {
				if (field.getJavaType().isEnum()) {
					String enumName = field.getJavaType().getSimpleName();
					enumFields.add(entity.getName() + "." + field.getName() + " = " + enumName);
				}
			}
		}

		// Yeni bir enum alanı eklenince burası başarısız olur; alan yukarıdaki listeye de eklenmelidir
		assertThat(enumFields).containsExactlyInAnyOrder(
				"User.role = UserRole",
				"User.status = UserStatus",
				"VerificationCode.purpose = CodePurpose",
				"VerificationCode.pendingRole = UserRole",
				"Business.status = BusinessStatus",
				"Booking.source = BookingSource",
				"Booking.status = BookingStatus",
				"Booking.cancelledByRole = UserRole",
				"Payment.status = PaymentStatus",
				"Payment.declineReason = DeclineReason",
				"PlayerAd.status = AdStatus",
				"PlayerAd.closeReason = AdCloseReason",
				"AdPosition.position = PlayerPosition",
				"AdPosition.level = PlayerLevel",
				"JoinRequest.status = JoinRequestStatus",
				"Complaint.reason = ComplaintReason",
				"Complaint.result = ComplaintResult",
				"Notification.type = NotificationType",
				"Notification.targetType = NotificationTargetType");
	}

	// Yardımcılar

	/** Kısıtın kabul ettiği değerleri okur. */
	private List<String> databaseValues(String constraintName) {
		// PostgreSQL kısıtı metin olarak verir; değerler tek tırnak içindedir: ... 'APP' ... 'PHONE' ...
		String definition = jdbcTemplate.queryForObject(
				"select pg_get_constraintdef(oid) from pg_constraint where conname = ?", String.class, constraintName);

		// Metin tırnaklardan bölününce tırnak içindeki değerler 1, 3, 5... numaralı parçalarda kalır
		String[] parts = definition.split("'");
		List<String> values = new ArrayList<>();
		for (int i = 1; i < parts.length; i += 2) {
			values.add(parts[i]);
		}
		return values;
	}

}
