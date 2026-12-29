package com.sahabul.unit.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.util.Texts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TextsTest {

	@Test
	@DisplayName("Yazının yalnız başındaki ve sonundaki boşluklar atılır")
	void stripsOuterSpaces() {
		assertThat(Texts.strip("  Merkez Halı Saha \n")).isEqualTo("Merkez Halı Saha");
	}

	@Test
	@DisplayName("İstekte gelmeyen alan boş kalır, hata oluşmaz")
	void keepsMissingValue() {
		assertThat(Texts.strip(null)).isNull();
	}

	@Test
	@DisplayName("İsteğe bağlı alanda yalnız boşluk varsa alan boş sayılır")
	void turnsBlankIntoMissingValue() {
		assertThat(Texts.stripToNull(" \n ")).isNull();
		assertThat(Texts.stripToNull(null)).isNull();
		assertThat(Texts.stripToNull("  Zemin yeni. ")).isEqualTo("Zemin yeni.");
	}

}
