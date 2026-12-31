package com.sahabul.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.agent.TestRunner.Result;
import com.sahabul.agent.TestRunner.Status;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;

class MavenTestRunnerTest {

	@TempDir
	private Path folder;

	@Test
	@DisplayName("Hatasız biten test geçti sayılır")
	void readsPassedTest() throws IOException {
		Document report = xml("<testsuite tests=\"1\" skipped=\"0\"><testcase/></testsuite>");

		assertThat(MavenTestRunner.readResult(report).passed()).isTrue();
	}

	@Test
	@DisplayName("Düşen testin hata mesajı ve yalnız uyarı ile hata logları alınır")
	void readsFailedTest() throws IOException {
		Document report = xml("""
				<testsuite tests="1" skipped="0"><testcase><failure>expected: 409</failure>
				<system-out>12:00  INFO açıldı
				12:01  WARN saat dolu</system-out></testcase></testsuite>""");

		Result result = MavenTestRunner.readResult(report);

		assertThat(result.status()).isEqualTo(Status.FAILED);
		assertThat(result.output()).contains("expected: 409");
		assertThat(result.logs()).contains("saat dolu").doesNotContain("açıldı");
	}

	@Test
	@DisplayName("Atlanan test geçti sayılmaz")
	void rejectsSkippedTest() throws IOException {
		Document report = xml("<testsuite tests=\"1\" skipped=\"1\"><testcase/></testsuite>");

		assertThat(MavenTestRunner.readResult(report).passed()).isFalse();
	}

	@Test
	@DisplayName("Maven hata satırı yazmadan durursa çıktının sonu alınır")
	void readsMavenErrors() {
		assertThat(MavenTestRunner.errorLines("[INFO] başladı\n[ERROR] sembol yok")).isEqualTo("[ERROR] sembol yok");
		assertThat(MavenTestRunner.errorLines("komut bulunamadı")).isEqualTo("komut bulunamadı");
	}

	@Test
	@DisplayName("Test çalışırken gizli değerleri göremez; .env dosyasındakilerin yerine geçersiz değer görür")
	void hidesSecrets() {
		Map<String, String> environment = new HashMap<>(Map.of("GEMINI_API_KEY", "gizli", "PATH", "yol"));

		MavenTestRunner.hideSecrets(environment, List.of("DATABASE_URL", "GEMINI_API_KEY"));

		assertThat(environment)
			.isEqualTo(Map.of("PATH", "yol", "DATABASE_URL", "kapali", "GEMINI_API_KEY", "kapali"));
	}

	@Test
	@DisplayName("JaCoCo raporundan yüzde ve hiç çalışmayan satırlar okunur")
	void readsCoverage() throws IOException {
		Coverage coverage = Coverage.read(xml("""
				<report><package name="com/sahabul"><sourcefile name="Booking.java">
				<line nr="3" ci="4"/><line nr="4" ci="2"/><line nr="5" ci="1"/><line nr="9" ci="0"/>
				</sourcefile></package></report>"""));

		assertThat(coverage.percent()).isEqualTo("%75,0 (3 / 4 satır)");
		assertThat(coverage.uncovered()).containsExactly("com/sahabul/Booking.java: satır 9");
	}

	private Document xml(String content) throws IOException {
		Path file = folder.resolve("rapor.xml");
		Files.writeString(file, content);
		return MavenTestRunner.readXml(file);
	}

}
