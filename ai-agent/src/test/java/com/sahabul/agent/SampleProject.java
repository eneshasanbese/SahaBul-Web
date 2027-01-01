package com.sahabul.agent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Testlerin geçici klasörde kurduğu küçük bir proje. Gerçek projeye dokunulmaz. */
class SampleProject {

	static final String QUOTE = "Oyuncu bugünden en çok 14 gün sonrasına rezervasyon yapabilir.";

	final Path root;

	SampleProject(Path folder) throws IOException {
		root = folder.resolve("web-depo");
		write("backend/src/main/java/com/sahabul/Booking.java", "package com.sahabul;\nclass Booking { }\n");
		write("web/src/App.tsx", "import x from 'x'\nconst App = () => <p style={{ color: 'red' }} />\n");
		write(ProjectFiles.TESTS + "/unit/booking/BookingTest.java",
				"class BookingTest {\n\t@DisplayName(\"Geçmiş saat seçilemez\")\n\tvoid rejectsPast() { }\n}\n");
		write(ProjectFiles.TESTS + "/support/TestUsers.java", "class TestUsers { }\n");
		write("AGENTS.md", "## Test yazımı\n\n### Yazım\n\n- Test kısadır.\n\n### Mevcut testler\n\n- Sorulur.\n\n"
						+ "### E2E testleri\n\n- Chrome açılır.\n\n### Son\n");
		write("backend/.env", "GIZLI_DEGER=cok-gizli\n");
		write("../docs/01-project-overview.md", "## 4. Temel kurallar\n\n1. Kural bir.\n\n## 5. Kapsam\n\nKapsam.\n");
		write("../docs/02-functional-requirements.md", "- **FR-26** " + QUOTE + "\n");
	}

	Path docs() {
		return root.resolveSibling("docs");
	}

	void write(String path, String content) throws IOException {
		Path file = root.resolve(path);
		Files.createDirectories(file.getParent());
		Files.writeString(file, content);
	}

	boolean has(String path) {
		return Files.exists(root.resolve(path));
	}

	/** Gereksinime dayanan, kabul edilebilir bir eksik. */
	static Gap gap(String className) {
		return gap(className, "Sınır sınanmamış");
	}

	static Gap gap(String className, String reason) {
		return new Gap("15 gün sonrasına rezervasyon yapılamaz", "FR-26", QUOTE, "İstek reddedilir", "unit", "booking",
				className, reason, List.of("backend/src/main/java/com/sahabul/Booking.java"),
				"unit/booking/BookingTest.java");
	}

	/** Kurallara uyan bir test dosyası. */
	static String code(String className) {
		return """
				package com.sahabul.unit.agent.booking;

				class %s {

					@Test
					void rejectsFarDay() {
						assertThat(1).isEqualTo(1);
					}

				}
				""".formatted(className);
	}

}
