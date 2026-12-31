package com.sahabul.agent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/** Ajanın dosya yazabildiği tek yer. İzinli klasörlerin dışına yazmaz, var olan dosyayı değiştirmez. */
class AgentFiles {

	private static final String REPORTS = "backend/src/test/resources/agent/raporlar";

	private static final List<String> ALLOWED = List.of(ProjectFiles.TESTS + "/unit/agent",
			ProjectFiles.TESTS + "/integration/agent", ProjectFiles.TESTS + "/e2e/agent", REPORTS);

	private final Path root;

	/** Bu çalışmada yazılan dosyalar; ajan yalnız bunları düzeltebilir veya silebilir. */
	private final Set<Path> written = new TreeSet<>();

	AgentFiles(Path root) {
		this.root = root.toAbsolutePath().normalize();
	}

	void save(String path, String content) {
		Path file = root.resolve(path).normalize();
		if (!isAllowed(file)) {
			throw new IllegalArgumentException("Ajan buraya yazamaz: " + path);
		}
		if (Files.exists(file) && !written.contains(file)) {
			throw new IllegalArgumentException("Ajan var olan dosyayı değiştiremez: " + path);
		}
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, content);
			written.add(file);
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	/** Bu çalışmada yazılmamış dosya silinmez. */
	void delete(String path) {
		Path file = root.resolve(path).normalize();
		if (!written.remove(file)) {
			return;
		}
		try {
			Files.delete(file);
			deleteEmptyFolders(file.getParent());
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	String saveReport(String name, String content) {
		String path = REPORTS + "/" + name;
		save(path, content);
		return path;
	}

	Set<Path> written() {
		return Set.copyOf(written);
	}

	private void deleteEmptyFolders(Path folder) throws IOException {
		try (Stream<Path> files = Files.list(folder)) {
			if (files.findAny().isPresent() || !isAllowed(folder)) {
				return;
			}
		}
		Files.delete(folder);
		deleteEmptyFolders(folder.getParent());
	}

	private boolean isAllowed(Path file) {
		return ALLOWED.stream().anyMatch(folder -> file.startsWith(root.resolve(folder)));
	}

}
