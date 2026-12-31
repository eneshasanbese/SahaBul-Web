package com.sahabul.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AgentFilesTest {

	private static final String NEW_TEST = ProjectFiles.TESTS + "/unit/agent/booking/NewTest.java";

	@TempDir
	private Path folder;

	private SampleProject project;

	private AgentFiles files;

	@BeforeEach
	void createProject() throws IOException {
		project = new SampleProject(folder);
		files = new AgentFiles(project.root);
	}

	@Test
	@DisplayName("Ajan kendi klasörüne yeni test yazabilir")
	void savesNewTest() {
		files.save(NEW_TEST, "yeni");

		assertThat(project.root.resolve(NEW_TEST)).hasContent("yeni");
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"backend/src/main/java/com/sahabul/New.java",
			"web/src/New.tsx",
			"backend/pom.xml",
			".github/workflows/pipeline.yml",
			ProjectFiles.TESTS + "/unit/booking/NewTest.java",
			ProjectFiles.TESTS + "/support/NewHelper.java",
			ProjectFiles.TESTS + "/unit/agent/../booking/NewTest.java",
			"../disarida.txt" })
	@DisplayName("Ajan izinli klasörlerin dışına yazamaz")
	void rejectsOtherFolders(String path) {
		assertThatThrownBy(() -> files.save(path, "x")).hasMessageContaining("Ajan buraya yazamaz");

		assertThat(project.has(path)).isFalse();
	}

	@Test
	@DisplayName("Ajan önceki çalışmada eklenmiş testi değiştiremez ve silemez")
	void keepsOlderAgentTest() throws IOException {
		project.write(NEW_TEST, "eski");

		assertThatThrownBy(() -> files.save(NEW_TEST, "yeni")).hasMessageContaining("var olan dosyayı değiştiremez");
		files.delete(NEW_TEST);

		assertThat(project.root.resolve(NEW_TEST)).hasContent("eski");
	}

	@Test
	@DisplayName("Ajan bu çalışmada yazdığı testi düzeltebilir ve silebilir; boş klasör kalmaz")
	void changesOwnTest() {
		files.save(NEW_TEST, "ilk");
		files.save(NEW_TEST, "düzeltilmiş");
		assertThat(project.root.resolve(NEW_TEST)).hasContent("düzeltilmiş");

		files.delete(NEW_TEST);

		assertThat(project.has(ProjectFiles.TESTS + "/unit/agent")).isFalse();
		assertThat(project.has(ProjectFiles.TESTS + "/unit/booking")).isTrue();
	}

}
