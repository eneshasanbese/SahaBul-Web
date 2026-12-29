package com.sahabul.unit.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Veritabanı, aynı kaydı reddederken yalnız ihlal edilen indeksin adını bildirir. */
class ErrorCodeTest {

	@Test
	@DisplayName("Koda bağlı indeksin ihlali o kodu verir (FR-01)")
	void findsCodeOfIndex() {
		ErrorCode code = ErrorCode.ofUniqueIndex("uk_users_phone");

		assertThat(code).isEqualTo(ErrorCode.PHONE_ALREADY_REGISTERED);
	}

	@Test
	@DisplayName("Aynı sahada aynı saate ikinci rezervasyon, saatin dolduğunu bildiren kodu verir (FR-27)")
	void findsCodeOfTakenSlot() {
		ErrorCode code = ErrorCode.ofUniqueIndex("uk_bookings_pitch_id_starts_at");

		assertThat(code).isEqualTo(ErrorCode.SLOT_TAKEN);
	}

	@Test
	@DisplayName("Hiçbir koda bağlı olmayan indeksin ihlali genel çakışma kodunu verir")
	void usesConflictForOtherIndexes() {
		ErrorCode code = ErrorCode.ofUniqueIndex("uk_sessions_token_hash");

		assertThat(code).isEqualTo(ErrorCode.CONFLICT);
	}

}
