package com.sahabul.unit.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.auth.SessionTokens;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SessionTokensTest {

	@Test
	@DisplayName("Oturum anahtarı 43 karakterdir ve adreste sorun çıkaracak karakter içermez (FR-10)")
	void generatesUrlSafeToken() {
		String token = SessionTokens.generate();

		assertThat(token).matches("[A-Za-z0-9_-]{43}");
	}

	@Test
	@DisplayName("Her oturum anahtarı farklıdır (FR-10)")
	void generatesDifferentTokens() {
		String firstToken = SessionTokens.generate();
		String secondToken = SessionTokens.generate();

		assertThat(firstToken).isNotEqualTo(secondToken);
	}

	@Test
	@DisplayName("Anahtarın özeti SHA-256 ile alınır (FR-10)")
	void hashesWithSha256() {
		String hash = SessionTokens.hash("abc");

		// "abc" metninin SHA-256 standardında yayınlanmış özeti
		assertThat(hash).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
	}

}
