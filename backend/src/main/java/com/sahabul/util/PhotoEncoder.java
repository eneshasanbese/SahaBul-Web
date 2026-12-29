package com.sahabul.util;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.coobird.thumbnailator.Thumbnails;

/** Yüklenen saha fotoğrafını denetler ve saklanacak iki kopyasını üretir (FR-15). */
public final class PhotoEncoder {

	private static final int MAX_LONG_EDGE = 1280;

	private static final int THUMBNAIL_LONG_EDGE = 400;

	private static final double QUALITY = 0.85;

	/** Fotoğrafın kendi ölçüsündeki ve küçültülmüş kopyası; ikisi de JPEG'dir. */
	public record EncodedPhoto(byte[] image, byte[] thumbnail) {
	}

	private PhotoEncoder() {
	}

	/** Dosya JPEG değilse, bozuksa veya uzun kenarı 1280 pikseli geçiyorsa {@link IOException} fırlatır. */
	public static EncodedPhoto encode(byte[] file) throws IOException {
		try {
			check(file);
			// Thumbnailator resmi EXIF'teki yöne göre çevirir. Resim yeniden yazıldığı için
			// dosyadaki çekim yeri ve telefon bilgisi kopyalara geçmez
			BufferedImage photo = Thumbnails.of(new ByteArrayInputStream(file)).scale(1).asBufferedImage();
			int longEdge = Math.max(photo.getWidth(), photo.getHeight());
			double thumbnailScale = Math.min(1, (double) THUMBNAIL_LONG_EDGE / longEdge);
			return new EncodedPhoto(toJpeg(photo, 1), toJpeg(photo, thumbnailScale));
		} catch (RuntimeException exception) {
			// Bozuk dosyada resim okuyucusu bazen IOException dışında bir hata verir
			throw new IOException("Fotoğraf okunamadı", exception);
		}
	}

	private static void check(byte[] file) throws IOException {
		try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(file))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				throw new IOException("Dosya resim değil");
			}
			ImageReader reader = readers.next();
			try {
				check(reader, input);
			} finally {
				reader.dispose();
			}
		}
	}

	private static void check(ImageReader reader, ImageInputStream input) throws IOException {
		if (!reader.getFormatName().equalsIgnoreCase("jpeg")) {
			throw new IOException("Dosya JPEG değil");
		}
		// Ölçü dosyanın başından okunur; büyük resim belleğe hiç açılmaz
		reader.setInput(input);
		if (Math.max(reader.getWidth(0), reader.getHeight(0)) > MAX_LONG_EDGE) {
			throw new IOException("Fotoğraf çok büyük");
		}
		// Java yarım kalmış dosyayı hata vermeden açar, eksik yeri gri bırakır; yalnız uyarı verir
		AtomicBoolean damaged = new AtomicBoolean();
		reader.addIIOReadWarningListener((source, warning) -> damaged.set(true));
		reader.read(0);
		if (damaged.get()) {
			throw new IOException("Dosya bozuk veya yarım");
		}
	}

	private static byte[] toJpeg(BufferedImage photo, double scale) throws IOException {
		ByteArrayOutputStream file = new ByteArrayOutputStream();
		Thumbnails.of(photo).scale(scale).outputFormat("jpg").outputQuality(QUALITY).toOutputStream(file);
		return file.toByteArray();
	}

}
