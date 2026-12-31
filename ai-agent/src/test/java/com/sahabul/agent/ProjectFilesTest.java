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
	@DisplayName("Backend ve web kodu okunur, gizli değerler okunmaz")
	void readsSourceWithoutSecrets() {
		assertThat(files.sourceCode()).contains("class Booking", "const App").doesNotContain("cok-gizli", "import x");
	}

	@Test
	@DisplayName("Kaynak kod yer kaplamasın diye girintisiz gönderilir")
	void removesIndentation() throws IOException {
		project.write("web/src/App.tsx", "a {\n\n\t\tb\n}\n");

		assertThat(files.sourceCode()).contains("a {\nb\n}");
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
	@DisplayName("Mevcut testlerin dosyası ve ne sınadığı listelenir")
	void listsExistingTests() {
		assertThat(files.existingTests()).contains("unit/booking/BookingTest.java\n- Geçmiş saat seçilemez");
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
