package com.sahabul.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** {@code web/} klasöründe {@code npm run build} ile derlenen sayfaların yeri. */
final class BuiltWebPages {

	private static final Path WEB = Path.of("..", "web").toAbsolutePath().normalize();

	private BuiltWebPages() {
	}

	/** Sayfalar derlenmemişse veya kod sonradan değiştiyse hata verir; testler eski sayfaları sınamaz. */
	static String location() {
		Path page = WEB.resolve("dist/index.html");
		if (!Files.exists(page) || lastChange(page) < lastSourceChange()) {
			throw new IllegalStateException("Web sayfaları derlenmemiş veya eski. web/ içinde: npm run build");
		}
		return page.getParent().toUri().toString();
	}

	private static long lastSourceChange() {
		long last = 0;
		for (Path file : sourceFiles()) {
			last = Math.max(last, lastChange(file));
		}
		return last;
	}

	private static List<Path> sourceFiles() {
		try (Stream<Path> files = Files.walk(WEB.resolve("src"))) {
			return files.filter(Files::isRegularFile).toList();
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	private static long lastChange(Path file) {
		return file.toFile().lastModified();
	}

}
