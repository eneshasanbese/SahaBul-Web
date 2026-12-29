package com.sahabul.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sahabul.SahabulApplication;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApplicationLanguageTest {

	@Test
	@DisplayName("Uygulama, Türkçe bilgisayarda da dilden bağımsız çalışır (FR-56)")
	void usesNeutralLanguage() {
		Locale computerLanguage = Locale.getDefault();
		Locale.setDefault(Locale.forLanguageTag("tr-TR"));
		try {
			// Olmayan bir ayar kaynağı verilir: uygulama dili seçer ama veritabanına bağlanmadan durur
			assertThrows(RuntimeException.class,
					() -> SahabulApplication.main(new String[] {"--spring.config.import=olmayan:kaynak"}));

			assertThat(Locale.getDefault()).isEqualTo(Locale.ROOT);
		} finally {
			Locale.setDefault(computerLanguage);
		}
	}

}
