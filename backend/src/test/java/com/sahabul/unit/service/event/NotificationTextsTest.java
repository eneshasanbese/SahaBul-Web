package com.sahabul.unit.service.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.service.event.NotificationTexts;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NotificationTextsTest {

	private Locale computerLanguage;

	/** Metinler bilgisayarın dilinden etkilenmemelidir; testler İngilizce bilgisayarda çalışıyormuş gibi koşar. */
	@BeforeEach
	void useEnglish() {
		computerLanguage = Locale.getDefault();
		Locale.setDefault(Locale.ENGLISH);
	}

	@AfterEach
	void restoreLanguage() {
		Locale.setDefault(computerLanguage);
	}

	@Test
	@DisplayName("Sahanın yeri işletme ve saha adıyla yazılır (FR-56)")
	void writesPitch() {
		assertThat(NotificationTexts.pitch("Merkez Halı Saha", "A Sahası")).isEqualTo("Merkez Halı Saha · A Sahası");
	}

	@Test
	@DisplayName("Maçın tarihi ve saati Türkiye saatiyle yazılır (FR-56)")
	void writesMatch() {
		// Sondaki Z, UTC demektir; Türkiye'de saat 21.00'dir
		Instant startsAt = Instant.parse("2026-12-26T18:00:00Z");

		assertThat(NotificationTexts.match("A Sahası", startsAt)).isEqualTo("A Sahası, Cmt 26 Ara, 21:00");
	}

	@Test
	@DisplayName("Gece yarısındaki maç, Türkiye'deki yeni günün tarihiyle yazılır (FR-56)")
	void writesMidnightMatch() {
		Instant startsAt = Instant.parse("2026-12-26T21:00:00Z");

		assertThat(NotificationTexts.match("A Sahası", startsAt)).isEqualTo("A Sahası, Paz 27 Ara, 00:00");
	}

	@ParameterizedTest
	@CsvSource({"21, Pzt", "22, Sal", "23, Çar", "24, Per", "25, Cum", "26, Cmt", "27, Paz"})
	@DisplayName("Gün adları kısa ve Türkçedir (FR-56)")
	void writesDayNames(int day, String expected) {
		Instant startsAt = Instant.parse("2026-12-" + day + "T12:00:00Z");

		assertThat(NotificationTexts.match("Saha", startsAt)).startsWith("Saha, " + expected + " ");
	}

	@ParameterizedTest
	@CsvSource({"01, Oca", "02, Şub", "03, Mar", "04, Nis", "05, May", "06, Haz", "07, Tem", "08, Ağu", "09, Eyl",
			"10, Eki", "11, Kas", "12, Ara"})
	@DisplayName("Ay adları kısa ve Türkçedir, ayın gününün başına sıfır konmaz (FR-56)")
	void writesMonthNames(String month, String expected) {
		Instant startsAt = Instant.parse("2026-" + month + "-05T12:00:00Z");

		assertThat(NotificationTexts.match("Saha", startsAt)).endsWith(" 5 " + expected + ", 15:00");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			900        | 900 TL
			1500       | 1.500 TL
			1500.00    | 1.500 TL
			1250.50    | 1.250,50 TL
			1234567.05 | 1.234.567,05 TL
			""")
	@DisplayName("Tutarda binler noktayla ayrılır, kuruş yalnız varsa yazılır (FR-56)")
	void writesMoney(BigDecimal amount, String expected) {
		assertThat(NotificationTexts.money(amount)).isEqualTo(expected);
	}

}
