package com.sahabul.agent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/** Ajan başlarken projenin dosyalarını aklında tutar, sonunda izinsiz bir değişiklik olup olmadığına bakar. */
class ChangeGuard {

	/** Derlemenin ürettiği klasörler ve git'in kendi dosyaları. */
	private static final Set<String> SKIPPED = Set.of(".git", "target", "node_modules", "dist");

	private final Path root;

	private final Map<Path, Integer> before;

	ChangeGuard(Path root) {
		this.root = root.toAbsolutePath().normalize();
		this.before = readAll();
	}

	/** Ajanın yazmadığı ama değişen, eklenen veya silinen dosyalar. */
	List<String> unexpectedChanges(Set<Path> writtenByAgent) {
		Map<Path, Integer> after = readAll();
		Set<Path> all = new TreeSet<>(before.keySet());
		all.addAll(after.keySet());
		return all.stream()
			.filter(file -> !writtenByAgent.contains(file))
			.filter(file -> !Objects.equals(before.get(file), after.get(file)))
			.map(file -> root.relativize(file).toString().replace('\\', '/'))
			.toList();
	}

	private Map<Path, Integer> readAll() {
		Map<Path, Integer> files = new HashMap<>();
		try {
			Files.walkFileTree(root, new SimpleFileVisitor<>() {

				@Override
				public FileVisitResult preVisitDirectory(Path folder, BasicFileAttributes attributes) {
					return SKIPPED.contains(folder.getFileName().toString()) ? FileVisitResult.SKIP_SUBTREE
							: FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
					files.put(file, Arrays.hashCode(Files.readAllBytes(file)));
					return FileVisitResult.CONTINUE;
				}

			});
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
		return files;
	}

}
