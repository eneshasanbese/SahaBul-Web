package com.sahabul.agent;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Yapay zekânın seçtiği kuralı ve yazdığı kodu, dosyaya kaydetmeden önce denetler. */
class CodeRules {

	private static final Set<String> TYPES = Set.of("unit", "integration", "e2e");

	private static final Pattern TEST = Pattern.compile("@(Test|ParameterizedTest|RepeatedTest|TestFactory)\\b");

	/** Sonucu kontrol eden satırlar. */
	private static final Pattern CHECK = Pattern
		.compile("\\b(assert\\w+|andExpect|waitForText|waitUntilGone|waitForAddress)\\s*\\(");

	/**
	 * Test yalnız geçici veritabanını ve sahte servisleri kullanır: dosya, ağ, komut, ortam değişkeni ve ayar
	 * değiştirme yasaktır; bu sözcükler Unicode koduyla da gizlenemez. Hatayı yakalayan veya
	 * testi atlayan kod da kabul edilmez.
	 */
	private static final List<String> FORBIDDEN = List.of("java.io", "java.nio.file", "java.net", "java.lang.reflect",
			"ProcessBuilder", "Runtime.", "System.", "Thread.", "ClassLoader", "Class.forName", "HttpClient",
			"RestTemplate", "RestClient", "WebClient", "DriverManager", "DataSource", "JavascriptExecutor", "Cdp", "@Value",
			"Environment", "PropertySource", "@ActiveProfiles", "properties =", "@Disabled", "@Enabled", "assume",
			"catch (", "catch(", "http://", "https://", "\\u");

	private final String requirements;

	CodeRules(String requirements) {
		this.requirements = simplify(requirements);
	}

	/** Seçilen kuralda sorun varsa nedenini, yoksa boş liste verir. */
	List<String> checkGap(Gap gap) {
		List<String> problems = new ArrayList<>();
		if (!TYPES.contains(gap.type())) {
			problems.add("Test türü geçersiz: " + gap.type());
		}
		if (!gap.topic().matches("[a-z]+")) {
			problems.add("Konu klasörü geçersiz: " + gap.topic());
		}
		if (!gap.className().matches("[A-Z][A-Za-z0-9]*Test")) {
			problems.add("Sınıf adı geçersiz: " + gap.className());
		}
		String quote = simplify(gap.requirementQuote());
		if (quote.length() < 15 || !requirements.contains(quote)) {
			problems.add("Beklenen sonucun dayandığı cümle gereksinimlerde yok: \"" + gap.requirementQuote() + "\"");
		}
		return problems;
	}

	/** Yazılan kodda sorun varsa nedenini, yoksa boş liste verir. */
	List<String> checkCode(Gap gap, String code) {
		List<String> problems = new ArrayList<>();
		if (!code.contains("package " + gap.packageName() + ";")) {
			problems.add("Paket adı " + gap.packageName() + " olmalı");
		}
		if (!Pattern.compile("\\bclass " + gap.className() + "\\b").matcher(code).find()) {
			problems.add("Sınıf adı " + gap.className() + " olmalı");
		}
		if (count(TEST, code) != 1) {
			problems.add("Dosyada tam bir test metodu olmalı");
		}
		if (count(CHECK, code) == 0) {
			problems.add("Test hiçbir sonucu kontrol etmiyor");
		}
		FORBIDDEN.stream().filter(code::contains).forEach(word -> problems.add("Kullanılması yasak: " + word));
		problems.addAll(checkType(gap, code));
		return problems;
	}

	/** Düzeltme, testin kontrollerini azaltarak yapılamaz. */
	List<String> checkFix(String oldCode, String newCode) {
		return count(CHECK, newCode) < count(CHECK, oldCode)
				? List.of("Düzeltme, testin kontrollerinden birini siliyor") : List.of();
	}

	static boolean isCheck(String line) {
		return CHECK.matcher(line).find();
	}

	private static List<String> checkType(Gap gap, String code) {
		boolean opensSpring = code.contains("SpringBootTest") || code.contains("TestcontainersConfiguration");
		return switch (gap.type()) {
			case "unit" -> opensSpring ? List.of("Unit testi Spring veya veritabanı açamaz") : List.of();
			// Geçici veritabanı seçilmezse test başka bir veritabanına bağlanmaya çalışır
			case "integration" -> code.contains("TestcontainersConfiguration.class") ? List.<String>of()
					: List.of("Integration testi TestcontainersConfiguration ile geçici veritabanı açmalı");
			default -> code.contains("extends BrowserTestBase") ? List.<String>of()
					: List.of("E2E testi BrowserTestBase'ten türemeli");
		};
	}

	private static long count(Pattern pattern, String code) {
		return pattern.matcher(code).results().count();
	}

	/** Boşluk, kalın yazı ve bağlantı farkları alıntıyı bozmasın. */
	private static String simplify(String text) {
		return text.replaceAll("\\[([^]]*)]\\([^)]*\\)", "$1").replaceAll("[*`]", "").replaceAll("\\s+", " ").strip();
	}

}
