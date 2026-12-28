package com.sahabul.exception;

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
	INTERNAL_ERROR("Beklenmeyen bir hata oluştu.");

	private final String detail;

	/** Bu indeks ihlal edilince cevapta bu kod döner; indekse bağlı olmayan kodda {@code null}. */
	private final String uniqueIndex;

	ErrorCode(String detail) {
		this(detail, null);
	}

	ErrorCode(String detail, String uniqueIndex) {
		this.detail = detail;
		this.uniqueIndex = uniqueIndex;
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
