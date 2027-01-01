package com.sahabul.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CodeRulesTest {

	private final CodeRules rules = new CodeRules("- **FR-26** Oyuncu bugünden en çok [14 gün](x.md) sonrasına\n"
			+ "  rezervasyon yapabilir.");

	private final Gap gap = SampleProject.gap("FarDayTest");

	private final String code = SampleProject.code("FarDayTest");

	@Test
	@DisplayName("Gereksinimdeki cümleye dayanan kural kabul edilir; satır sonu ve bağlantı farkı önemsizdir")
	void acceptsRealQuote() {
		assertThat(rules.checkGap(gap)).isEmpty();
	}

	@Test
	@DisplayName("Gereksinimde yazmayan bir cümleye dayanan kural reddedilir")
	void rejectsInventedQuote() {
		Gap invented = new Gap("t", "FR-26", "Oyuncu 30 gün sonrasına rezervasyon yapabilir.", "e", "unit", "booking",
				"FarDayTest", "r", List.of(), "");

		assertThat(rules.checkGap(invented)).singleElement().asString().contains("gereksinimlerde yok");
	}

	@Test
	@DisplayName("Klasör dışına çıkan konu ve sınıf adları reddedilir")
	void rejectsPathsInNames() {
		Gap escaping = new Gap("t", "FR-26", SampleProject.QUOTE, "e", "unit", "../support", "../TestUsers", "r",
				List.of(), "");

		assertThat(rules.checkGap(escaping)).hasSize(2);
	}

	@Test
	@DisplayName("Kurallara uyan test kabul edilir")
	void acceptsGoodCode() {
		assertThat(rules.checkCode(gap, code)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "System.getenv(\"X\");", "java.nio.file.Files.delete(null);", "new ProcessBuilder();",
			"HttpClient.newHttpClient();", "Thread.sleep(1);", "try { } catch (Exception e) { }", "@Disabled",
			"\\u0053ystem.exit(0);",
			"driver.executeCdpCommand(\"Network.disable\", Map.of());" })
	@DisplayName("Dosya, ağ, komut ve ortam değişkeni kullanan veya hatayı gizleyen test reddedilir")
	void rejectsForbiddenCode(String line) {
		String bad = code.replace("assertThat(1)", line + "\nassertThat(1)");

		assertThat(rules.checkCode(gap, bad)).isNotEmpty().allMatch(problem -> problem.contains("yasak"));
	}

	@Test
	@DisplayName("Hiçbir sonucu kontrol etmeyen test reddedilir")
	void rejectsTestWithoutCheck() {
		String empty = code.replace("assertThat(1).isEqualTo(1);", "new Booking();");

		assertThat(rules.checkCode(gap, empty)).containsExactly("Test hiçbir sonucu kontrol etmiyor");
	}

	@Test
	@DisplayName("Geçici veritabanını seçmeyen integration testi reddedilir")
	void requiresTemporaryDatabase() {
		Gap integration = new Gap("t", "FR-26", SampleProject.QUOTE, "e", "integration", "booking", "FarDayTest", "r",
				List.of(), "");
		String bad = code.replace(".unit.", ".integration.");
		String good = bad.replace("class FarDayTest", "@Import(TestcontainersConfiguration.class)\nclass FarDayTest");

		assertThat(rules.checkCode(integration, bad)).singleElement().asString().contains("geçici veritabanı");
		assertThat(rules.checkCode(integration, good)).isEmpty();
	}

	@Test
	@DisplayName("Bir kontrolü silen düzeltme reddedilir")
	void rejectsWeakerFix() {
		String twoChecks = code.replace("assertThat(1)", "assertThat(2).isPositive();\nassertThat(1)");

		assertThat(rules.checkFix(twoChecks, code)).isNotEmpty();
		assertThat(rules.checkFix(code, twoChecks)).isEmpty();
	}

}
