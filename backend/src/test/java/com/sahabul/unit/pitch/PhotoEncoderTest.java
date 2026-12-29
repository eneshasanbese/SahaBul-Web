package com.sahabul.unit.pitch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sahabul.support.TestPhotos;
import com.sahabul.util.PhotoEncoder;
import com.sahabul.util.PhotoEncoder.EncodedPhoto;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PhotoEncoderTest {

	/** Telefonun fotoğrafa yazdığı çekim yerinin yerine geçer. */
	private static final String LOCATION = "GIZLI-KONUM";

	// Ölçü

	@ParameterizedTest
	@CsvSource({
			// yüklenen, küçük kopya
			"1280, 960, 400, 300",
			"960, 1280, 300, 400",
			"401, 401, 400, 400",
			// 400 pikseli geçmeyen fotoğraf büyütülmez
			"400, 100, 400, 100",
			"200, 100, 200, 100"
	})
	@DisplayName("Fotoğraf kendi ölçüsünde, küçük kopyası en çok 400 piksel saklanır (FR-15)")
	void createsTwoCopies(int width, int height, int thumbnailWidth, int thumbnailHeight) throws IOException {
		EncodedPhoto photo = PhotoEncoder.encode(TestPhotos.jpeg(width, height));

		assertSize(photo.image(), width, height);
		assertSize(photo.thumbnail(), thumbnailWidth, thumbnailHeight);
	}

	@ParameterizedTest
	@CsvSource({"1281, 10", "10, 1281"})
	@DisplayName("Uzun kenarı 1280 pikseli geçen fotoğraf reddedilir (FR-15)")
	void rejectsTooLongEdge(int width, int height) throws IOException {
		assertRejected(TestPhotos.jpeg(width, height));
	}

	// Yön ve gizli bilgi

	@Test
	@DisplayName("Yan çekilmiş fotoğraf dik saklanır (FR-15)")
	void turnsPhotoUpright() throws IOException {
		EncodedPhoto photo = PhotoEncoder.encode(sidewaysPhoto());

		assertSize(photo.image(), 960, 1280);
		assertSize(photo.thumbnail(), 300, 400);
		// Soldaki kırmızı yarı, saat yönünde çevrilince üste gelir
		BufferedImage image = TestPhotos.open(photo.image());
		assertThat(new Color(image.getRGB(480, 100)).getRed()).isGreaterThan(200);
		assertThat(new Color(image.getRGB(480, 1180)).getBlue()).isGreaterThan(200);
	}

	@Test
	@DisplayName("Çekim yeri ve telefon bilgisi iki kopyada da saklanmaz (FR-15)")
	void removesHiddenInformation() throws IOException {
		byte[] file = sidewaysPhoto();
		assertThat(textOf(file)).contains("Exif", LOCATION);

		EncodedPhoto photo = PhotoEncoder.encode(file);

		assertThat(textOf(photo.image())).doesNotContain("Exif", LOCATION);
		assertThat(textOf(photo.thumbnail())).doesNotContain("Exif", LOCATION);
	}

	// Geçersiz dosya

	@Test
	@DisplayName("JPEG olmayan resim reddedilir (FR-15)")
	void rejectsPng() throws IOException {
		assertRejected(TestPhotos.png(200, 100));
	}

	@Test
	@DisplayName("Resim olmayan dosya ve boş dosya reddedilir (FR-15)")
	void rejectsOtherFiles() {
		assertRejected("merhaba".getBytes(StandardCharsets.UTF_8));
		assertRejected(new byte[0]);
	}

	@Test
	@DisplayName("Yarım kalmış JPEG reddedilir (FR-15)")
	void rejectsHalfFile() throws IOException {
		byte[] file = TestPhotos.jpeg(1280, 960);

		assertRejected(Arrays.copyOf(file, file.length / 2));
		// Yalnız resmin başlangıç bilgileri var
		assertRejected(Arrays.copyOf(file, 300));
	}

	// Yardımcılar

	private void assertSize(byte[] file, int width, int height) throws IOException {
		BufferedImage image = TestPhotos.open(file);
		assertThat(image.getWidth()).isEqualTo(width);
		assertThat(image.getHeight()).isEqualTo(height);
	}

	private void assertRejected(byte[] file) {
		assertThatThrownBy(() -> PhotoEncoder.encode(file)).isInstanceOf(IOException.class);
	}

	private String textOf(byte[] file) {
		return new String(file, StandardCharsets.ISO_8859_1);
	}

	/**
	 * 1280x960 fotoğrafın başına, telefonların yazdığı EXIF bölümünü ekler.
	 * Yön 6'dır: "resmi göstermeden önce saat yönünde çeyrek tur çevir".
	 */
	private byte[] sidewaysPhoto() throws IOException {
		byte[] photo = TestPhotos.jpeg(1280, 960);
		byte[] exif = {'E', 'x', 'i', 'f', 0, 0,
				// Başlık ve tek bilgi olduğu
				'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1,
				// 0x0112 numaralı bilgi, yani yön: 6
				0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0};
		byte[] location = LOCATION.getBytes(StandardCharsets.US_ASCII);

		ByteArrayOutputStream file = new ByteArrayOutputStream();
		// JPEG'in ilk 2 baytı başlangıç işaretidir; EXIF hemen arkasına girer
		file.write(photo, 0, 2);
		file.write(0xFF);
		file.write(0xE1);
		file.write(0);
		file.write(2 + exif.length + location.length);
		file.writeBytes(exif);
		file.writeBytes(location);
		file.write(photo, 2, photo.length - 2);
		return file.toByteArray();
	}

}
