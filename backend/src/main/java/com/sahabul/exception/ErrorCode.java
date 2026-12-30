package com.sahabul.exception;

import java.util.List;
import lombok.Getter;

/** Cevaptaki {@code code} ve {@code detail} alanları. Her modül kendi kodlarını buraya ekler. */
@Getter
public enum ErrorCode {

	INVALID_REQUEST("İstek okunamadı."),
	VALIDATION_FAILED("Bazı alanlar geçersiz."),
	UNAUTHENTICATED("Oturum yok veya kapanmış."),
	ACCESS_DENIED("Bu işlem için yetkin yok."),
	NOT_FOUND("Kayıt bulunamadı."),
	CONFLICT("Bu kayıt zaten var."),
	FILE_TOO_LARGE("Dosya çok büyük."),
	INTERNAL_ERROR("Beklenmeyen bir hata oluştu."),

	// Hesap
	EMAIL_ALREADY_REGISTERED("Bu e-posta adresiyle kayıtlı bir hesap var.", "uk_users_email", "email"),
	PHONE_ALREADY_REGISTERED("Bu telefon numarası başka bir hesapta kayıtlı.", "uk_users_phone", "phone"),
	WRONG_CURRENT_PASSWORD("Mevcut parola yanlış.", null, "currentPassword"),
	INVALID_CREDENTIALS("E-posta veya parola yanlış."),
	ACCOUNT_LOCKED("Çok fazla yanlış deneme yapıldı. 15 dakika sonra yeniden dene."),
	ACCOUNT_UNVERIFIED("Kaydın tamamlanmadı. Aynı e-postayla yeniden kayıt ol."),
	ACCOUNT_PASSIVE("Hesabın kapalı. Aynı e-postayla yeniden kayıt ol veya yeni bir davet kabul et."),
	ACCOUNT_SUSPENDED("Hesabın askıya alındı."),
	INVALID_CODE("Kod yanlış veya süresi dolmuş."),
	EMAIL_NOT_SENT("Kod gönderilemedi."),

	// İşletme
	TAX_NUMBER_IN_USE("Bu vergi numarasıyla başvuru yapılmış.", "uk_businesses_tax_number", "taxNumber"),
	APPLICATION_NOT_EDITABLE("Başvuru şu an değiştirilemez.", "uk_businesses_owner_id", null),
	APPLICATION_ALREADY_DECIDED("Bu başvuru zaten sonuçlanmış."),
	BUSINESS_NOT_APPROVED("İşletmen henüz onaylanmadı."),

	// Çalışan
	ALREADY_EMPLOYEE("Bu kişi zaten çalışanın."),
	INVITATION_NOT_SENT("Davet gönderilemedi."),
	INVITATION_CHANGED("Davetin durumu değişti."),
	OWNER_CANNOT_JOIN("İşletme hesabı çalışan olamaz."),
	ADMIN_CANNOT_JOIN("Yönetici hesabı çalışan olamaz."),
	ALREADY_WORKING("Zaten bir işletmede çalışıyorsun."),
	INVITATION_UNAVAILABLE("Bu davet şu an kabul edilemez. Davet eden işletmeyle görüş."),
	INVITATION_FULL("Kontenjan doldu."),
	LOGIN_REQUIRED("Önce giriş yap."),
	INVITATION_BLOCKED("Daveti henüz kabul edemezsin."),

	// Saha
	OWNER_SUSPENDED("İşletme sahibinin hesabı askıda."),
	PITCH_HAS_BOOKINGS("Sahada gelecek rezervasyon var."),
	PHOTO_LIMIT_REACHED("Bir sahaya en çok 5 fotoğraf eklenir."),
	INVALID_PHOTO("Fotoğraf okunamadı."),
	HOURS_OVERLAP("Bir günün kapanışı ertesi günün açılışını geçemez."),
	START_DATE_PAST("Başlangıç tarihi geçmiş."),

	// Takvim
	SLOT_TAKEN("Bu saat az önce doldu. Başka bir saat seç.", "uk_bookings_pitch_id_starts_at", null),
	SLOT_NOT_BOOKABLE("Bu saat artık seçilemez. Başka bir saat seç."),
	DATE_OUT_OF_RANGE("Bu tarih takvimde gösterilmez."),
	PITCH_NOT_PUBLISHED("Yayında olmayan sahaya telefon rezervasyonu girilemez."),
	PRICES_MISSING("Fiyatlar girilmeden telefon rezervasyonu girilemez."),

	// Ödeme
	HOLD_EXPIRED("Süre doldu."),
	BOOKING_ALREADY_PAID("Bu saatin ödemesi alındı."),
	NON_REFUNDABLE_NOT_ACCEPTED("Ödemek için bu kutuyu işaretle."),

	// İptal
	BOOKING_ALREADY_CANCELLED("Bu rezervasyon zaten iptal edilmiş."),
	CANCEL_WINDOW_CLOSED("Maça 3 saatten az kaldığı için iptal edilemez."),
	MATCH_STARTED("Maç başladığı için iptal edilemez."),

	// Değerlendirme
	REVIEW_NOT_ALLOWED("Bu rezervasyon değerlendirilemez."),
	ALREADY_REVIEWED("Bu rezervasyonu zaten değerlendirdin.", "uk_reviews_booking_id", null),

	// Oyuncu ilanı
	AD_ALREADY_OPEN("Bu rezervasyonun zaten açık bir ilanı var.", "uk_player_ads_booking_id", null),
	AD_WINDOW_CLOSED("Maça 30 dakikadan az kaldığı için ilan açılamaz."),

	// Katılma isteği
	ALREADY_REQUESTED("Bu ilana daha önce istek gönderdin.", "uk_join_requests_ad_id_player_id", null),
	POSITION_FULL("Bu yer az önce doldu. Başka bir satır seç."),
	JOIN_REQUEST_CHANGED("İsteğin durumu değişti."),
	AD_CLOSED("İlan kapandığı için oyuncu çıkarılamaz."),
	LAST_HOUR("Maça 1 saatten az kaldığı için katılım değiştirilemez."),

	// Şikâyet
	COMPLAINT_ALREADY_RESOLVED("Bu şikâyet zaten sonuçlanmış.");

	private final String detail;

	/** Bu indeks ihlal edilince cevapta bu kod döner; indekse bağlı olmayan kodda {@code null}. */
	private final String uniqueIndex;

	/** Hatanın ilgili olduğu form alanı; alanı olmayan kodda {@code null}. */
	private final String field;

	ErrorCode(String detail) {
		this(detail, null, null);
	}

	ErrorCode(String detail, String uniqueIndex, String field) {
		this.detail = detail;
		this.uniqueIndex = uniqueIndex;
		this.field = field;
	}

	/** Kodun kendi alanının hata satırı; kodun alanı yoksa boş liste. */
	public List<FieldErrorDetail> fieldErrors() {
		return field == null ? List.of() : List.of(new FieldErrorDetail(field, detail));
	}

	/** İhlal edilen benzersiz indeksin kodu; indeks hiçbir koda bağlı değilse {@link #CONFLICT}. */
	public static ErrorCode ofUniqueIndex(String indexName) {
		for (ErrorCode code : values()) {
			if (code.uniqueIndex != null && code.uniqueIndex.equals(indexName)) {
				return code;
			}
		}
		return CONFLICT;
	}

}
