package com.sahabul.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProjectFilesTest {

	@TempDir
	private Path folder;

	private SampleProject project;

	private ProjectFiles files;

	@BeforeEach
	void createProject() throws IOException {
		project = new SampleProject(folder);
		files = new ProjectFiles(project.root, project.docs());
	}

	@Test
	@DisplayName("Backend ve web kodu ayrı ayrı okunur, gizli değerler okunmaz")
	void readsSourceWithoutSecrets() {
		assertThat(files.backendCode()).contains("class Booking").doesNotContain("const App", "cok-gizli", "import x");
		assertThat(files.webCode()).contains("const App").doesNotContain("class Booking", "cok-gizli", "import x");
	}

	@Test
	@DisplayName("Kaynak kod yer kaplamasın diye girintisiz gönderilir")
	void removesIndentation() throws IOException {
		project.write("web/src/App.tsx", "a {\n\n\t\tb\n}\n");

		assertThat(files.webCode()).contains("a {\nb\n}");
	}

	@Test
	@DisplayName("Yapay zekâ .env dosyasını veya proje dışındaki bir dosyayı isteyerek okuyamaz")
	void refusesOtherFiles() {
		assertThat(files.show(List.of("backend/.env", "../docs/01-project-overview.md"))).isEmpty();
	}

	@Test
	@DisplayName("Gereksinimlerle birlikte yalnız temel kurallar bölümü okunur")
	void readsRequirements() {
		assertThat(files.requirements()).contains("Kural bir", "FR-26").doesNotContain("Kapsam");
	}

	@Test
	@DisplayName("Seçilen gereksinimin yalnız alıntısı değil, tamamı verilir")
	void showsWholeRequirement() throws IOException {
		project.write("../docs/02-functional-requirements.md",
				"- **FR-2** İki.\n- **FR-22** Fiyata göre aranır.\n  - En düşük fiyat kullanılır.\n- **FR-23** Yol tarifi.\n\n## Sonraki\n");

		assertThat(files.requirement("FR-22")).contains("Fiyata göre", "En düşük fiyat").doesNotContain("İki", "Yol");
		assertThat(files.requirement("FR-2, FR-23")).contains("İki", "Yol").doesNotContain("Fiyata", "Sonraki");
	}

	@Test
	@DisplayName("Benzer testlerin kodu verilir: adı geçen sınıflar ve aynı gereksinimi sınayanlar")
	void showsSimilarTests() throws IOException {
		project.write(ProjectFiles.TESTS + "/unit/booking/NamedTest.java", "class NamedTest { }\n");
		project.write(ProjectFiles.TESTS + "/unit/agent/booking/SameRuleTest.java",
				"class SameRuleTest {\n@DisplayName(\"Uzak gün (FR-26)\")\n}\n");
		project.write(ProjectFiles.TESTS + "/unit/booking/OtherRuleTest.java",
				"class OtherRuleTest {\n@DisplayName(\"Başka kural (FR-260)\")\n}\n");
		project.write(ProjectFiles.TESTS + "/e2e/FarDayPageTest.java",
				"class FarDayPageTest {\n@DisplayName(\"Sayfada uzak gün (FR-26)\")\n}\n");

		String similar = files.similarTests(SampleProject.gap("FarDayTest", "NamedTest bunu sınamaz"));

		assertThat(similar).contains("class NamedTest", "class SameRuleTest", "class BookingTest")
			.doesNotContain("OtherRuleTest", "FarDayPageTest");
	}

	@Test
	@DisplayName("Mevcut testlerin dosyası ve ne sınadığı listelenir")
	void listsExistingTests() {
		assertThat(files.existingTests()).contains("unit/booking/BookingTest.java\n- Geçmiş saat seçilemez");
	}

	@Test
	@DisplayName("Veri sınıfları ve enum'lar, istenmese de test yazana verilir")
	void showsDataClasses() throws IOException {
		project.write("backend/src/main/java/com/sahabul/entity/Pitch.java", "class Pitch { }\n");
		project.write("backend/src/main/java/com/sahabul/enums/UserRole.java", "enum UserRole { }\n");

		assertThat(files.dataClasses()).contains("class Pitch", "enum UserRole").doesNotContain("class Booking");
	}

	@Test
	@DisplayName("Sayfalardaki bütün data-testid satırları dosya adıyla listelenir")
	void listsTestIds() throws IOException {
		project.write("web/src/Search.tsx", "<div>\n\t<input data-testid=\"search\" />\n\t<Field testId=\"city\" />\n</div>\n");

		assertThat(files.testIds()).isEqualTo(
				"web/src/Search.tsx: <input data-testid=\"search\" />\nweb/src/Search.tsx: <Field testId=\"city\" />");
	}

	@Test
	@DisplayName("Test yazma kuralları AGENTS.md'den alınır")
	void readsTestRules() {
		assertThat(files.testRules("unit")).contains("Test kısadır").doesNotContain("Sorulur");
	}

	@Test
	@DisplayName("İstenen örnek test yoksa aynı konudan başka bir test verilir")
	void findsAnotherExample() {
		Gap gap = new Gap("t", "FR-26", "q", "e", "unit", "booking", "FarDayTest", "r", List.of(), "yok.java");

		assertThat(files.exampleTest(gap)).contains("class BookingTest");
	}

}
