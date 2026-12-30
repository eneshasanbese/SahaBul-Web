package com.sahabul.service.impl;

import com.sahabul.service.interfaces.IMailService;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Davet e-postalarını aynı anda gönderir; 10 kişinin cevabı sırayla beklenmez. */
@Slf4j
@Component
@RequiredArgsConstructor
class InvitationMails {

	private static final String SUBJECT = "SahaBul çalışan davetin";

	private static final String TEXT = """
			Merhaba %s,

			%s seni SahaBul'da çalışan olarak davet etti. Davet kodun: %s

			Kod %s tarihine kadar geçerlidir. Oyuncu hesabın varsa giriş yap ve Hesabım'da "Çalışan davetini kabul et"e \
			dokun. Yoksa giriş ekranında "Davet kodum var"a dokun.

			Bu daveti beklemiyorsan bu e-postayı dikkate alma.""";

	/** "3 Ocak 2027, 14:31" */
	private static final DateTimeFormatter EXPIRY = DateTimeFormatter
			.ofPattern("d MMMM yyyy, HH:mm", Locale.forLanguageTag("tr-TR")).withZone(TurkeyTime.ZONE);

	private final IMailService mailService;

	/** Kodun kendisi yalnız e-postada gider; veritabanında özeti durur. */
	record InvitationCode(String fullName, String email, String code, String codeHash) {
	}

	/** Hepsinin sonucunu bekler ve gönderilebilenleri döndürür; birinin hatası diğerlerini durdurmaz. */
	List<InvitationCode> send(String businessName, Instant expiresAt, List<InvitationCode> codes) {
		List<Future<Boolean>> results = new ArrayList<>();
		// Blok bitince executor kapanır; kapanış bütün gönderimlerin bitmesini bekler
		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			for (InvitationCode code : codes) {
				results.add(executor.submit(() -> trySend(businessName, expiresAt, code)));
			}
		}

		List<InvitationCode> sentCodes = new ArrayList<>();
		for (int i = 0; i < codes.size(); i++) {
			if (results.get(i).resultNow()) {
				sentCodes.add(codes.get(i));
			}
		}
		return sentCodes;
	}

	private boolean trySend(String businessName, Instant expiresAt, InvitationCode code) {
		try {
			mailService.send(code.email(), SUBJECT,
					TEXT.formatted(code.fullName(), businessName, code.code(), EXPIRY.format(expiresAt)));
			return true;
		} catch (RuntimeException exception) {
			log.error("Davet e-postası gönderilemedi", exception);
			return false;
		}
	}

}
