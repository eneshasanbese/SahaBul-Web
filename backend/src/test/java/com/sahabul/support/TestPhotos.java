package com.sahabul.support;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/** Testlere sol yarısı kırmızı, sağ yarısı mavi fotoğraf hazırlar. */
public final class TestPhotos {

	private TestPhotos() {
	}

	public static byte[] jpeg(int width, int height) throws IOException {
		return draw(width, height, "jpg");
	}

	public static byte[] png(int width, int height) throws IOException {
		return draw(width, height, "png");
	}

	/** Dosyayı ölçüsüne ve renklerine bakılabilecek resme çevirir. */
	public static BufferedImage open(byte[] file) throws IOException {
		return ImageIO.read(new ByteArrayInputStream(file));
	}

	private static byte[] draw(int width, int height, String format) throws IOException {
		BufferedImage picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D pen = picture.createGraphics();
		pen.setColor(Color.RED);
		pen.fillRect(0, 0, width / 2, height);
		pen.setColor(Color.BLUE);
		pen.fillRect(width / 2, 0, width - width / 2, height);
		pen.dispose();

		ByteArrayOutputStream file = new ByteArrayOutputStream();
		ImageIO.write(picture, format, file);
		return file.toByteArray();
	}

}
