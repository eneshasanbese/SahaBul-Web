package com.sahabul.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChangeGuardTest {

	private static final String SOURCE = "backend/src/main/java/com/sahabul/Booking.java";

	@TempDir
	private Path folder;

	private SampleProject project;

	private ChangeGuard guard;

	@BeforeEach
	void createProject() throws IOException {
		project = new SampleProject(folder);
		guard = new ChangeGuard(project.root);
	}

	@Test
	@DisplayName("Kaynak kodda değişen, eklenen ve silinen dosyalar bulunur")
	void findsEveryChange() throws IOException {
		project.write(SOURCE, "değişti");
		project.write("web/src/New.tsx", "yeni");
		Files.delete(project.root.resolve("AGENTS.md"));

		assertThat(guard.unexpectedChanges(Set.of())).containsExactlyInAnyOrder(SOURCE, "web/src/New.tsx",
				"AGENTS.md");
	}

	@Test
	@DisplayName("Ajanın yazdığı dosya ve derleme çıktıları izinsiz değişiklik sayılmaz")
	void allowsAgentFiles() throws IOException {
		AgentFiles files = new AgentFiles(project.root);
		files.save(ProjectFiles.TESTS + "/unit/agent/booking/NewTest.java", "yeni");
		project.write("backend/target/classes/Booking.class", "derlendi");

		assertThat(guard.unexpectedChanges(files.written())).isEmpty();
	}

}
