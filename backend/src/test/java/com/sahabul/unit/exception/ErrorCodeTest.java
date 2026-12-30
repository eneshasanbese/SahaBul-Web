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
	@DisplayName("Aynı rezervasyona ikinci yorum, zaten değerlendirildiğini bildiren kodu verir (FR-45)")
	void findsCodeOfSecondReview() {
		ErrorCode code = ErrorCode.ofUniqueIndex("uk_reviews_booking_id");

		assertThat(code).isEqualTo(ErrorCode.ALREADY_REVIEWED);
	}

	@Test
	@DisplayName("Rezervasyonun ikinci açık ilanı AD_ALREADY_OPEN kodunu verir (FR-48)")
	void findsCodeOfSecondAd() {
		ErrorCode code = ErrorCode.ofUniqueIndex("uk_player_ads_booking_id");

		assertThat(code).isEqualTo(ErrorCode.AD_ALREADY_OPEN);
	}

	@Test
	@DisplayName("Aynı ilana ikinci istek ALREADY_REQUESTED kodunu verir (FR-51)")
	void findsCodeOfSecondJoinRequest() {
		ErrorCode code = ErrorCode.ofUniqueIndex("uk_join_requests_ad_id_player_id");

		assertThat(code).isEqualTo(ErrorCode.ALREADY_REQUESTED);
	}

	@Test
	@DisplayName("Hiçbir koda bağlı olmayan indeksin ihlali genel çakışma kodunu verir")
	void usesConflictForOtherIndexes() {
		ErrorCode code = ErrorCode.ofUniqueIndex("uk_sessions_token_hash");

		assertThat(code).isEqualTo(ErrorCode.CONFLICT);
	}

}
