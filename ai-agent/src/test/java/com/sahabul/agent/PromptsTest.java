package com.sahabul.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PromptsTest {

	@TempDir
	private Path folder;

	@BeforeEach
	void writePrompt() throws IOException {
		Files.writeString(folder.resolve("ornek.md"), "Kod: {{code}}, ad: {{name}}");
	}

	@Test
	@DisplayName("Yerler doldurulur; koddaki süslü parantezler olduğu gibi kalır")
	void fillsPlaces() {
		String filled = new Prompts(folder).fill("ornek", Map.of("code", "style={{name}} $1", "name", "A"));

		assertThat(filled).isEqualTo("Kod: style={{name}} $1, ad: A");
	}

	@Test
	@DisplayName("Doldurulmamış yer kalırsa hata verilir")
	void rejectsMissingValue() {
		assertThatThrownBy(() -> new Prompts(folder).fill("ornek", Map.of("code", "x")))
			.hasMessageContaining("name");
	}

}
