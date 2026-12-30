package com.sahabul.unit.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.util.TurkishText;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TurkishTextTest {

	private final Locale originalLocale = Locale.getDefault();

	/** Bir test bilgisayarın dilini değiştirir; diğer testler etkilenmesin diye eski dil geri konur. */
	@AfterEach
	void restoreLocale() {
		Locale.setDefault(originalLocale);
	}

	@Test
	@DisplayName("Büyük harfler Türkçe kurala göre küçülür (FR-22)")
	void lowersLettersByTurkishRule() {
		String text = "IŞIK İnci ÇĞÖŞÜ";

		String searchKey = TurkishText.searchKey(text);

		assertThat(searchKey).isEqualTo("ışık inci çğöşü");
	}

	@Test
	@DisplayName("Bilgisayarın dili Türkçe olmasa da I harfi ı olur (FR-22)")
	void lowersByTurkishRuleOnNonTurkishMachine() {
		// Locale.ROOT hiçbir dile bağlı değildir; onun kuralında I harfi i olur
		Locale.setDefault(Locale.ROOT);

		String searchKey = TurkishText.searchKey("ILGIN");

		assertThat(searchKey).isEqualTo("ılgın");
	}

	@Test
	@DisplayName("Yalnız baştaki ve sondaki boşluklar atılır (FR-22)")
	void removesOnlyOuterSpaces() {
		// \t sekme, \n satır sonudur; ikisi de boşluk sayılır
		String text = " \t Halı Saha \n";

		String searchKey = TurkishText.searchKey(text);

		assertThat(searchKey).isEqualTo("halı saha");
	}

	@Test
	@DisplayName("Metin hiç verilmemişse sonuç boş metindir (FR-22)")
	void returnsEmptyTextForNull() {
		String text = null;

		String searchKey = TurkishText.searchKey(text);

		assertThat(searchKey).isEmpty();
	}

	@Test
	@DisplayName("Yalnız boşluktan oluşan metnin sonucu boş metindir (FR-22)")
	void returnsEmptyTextForBlank() {
		String text = "   ";

		String searchKey = TurkishText.searchKey(text);

		assertThat(searchKey).isEmpty();
	}

	@Test
	@DisplayName("E-posta aranırken I ve İ harfleri i olur, ı harfi değişmez (FR-61)")
	void lowersEmailSearch() {
		assertThat(TurkishText.emailKey(" ILGAZ@Example.com ")).isEqualTo("ilgaz@example.com");
		assertThat(TurkishText.emailKey("İLGAZ")).isEqualTo("ilgaz");
		assertThat(TurkishText.emailKey("ılgaz")).isEqualTo("ılgaz");
	}

	@Test
	@DisplayName("Aranan e-posta hiç verilmemişse sonuç boş metindir (FR-61)")
	void returnsEmptyEmailKeyForNull() {
		assertThat(TurkishText.emailKey(null)).isEmpty();
	}

}
