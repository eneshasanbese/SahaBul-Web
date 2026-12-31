package com.sahabul.agent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Prompt dosyalarını okur ve {{ad}} yazan yerleri doldurur. */
class Prompts {

	private static final Pattern PLACE = Pattern.compile("\\{\\{(\\w+)}}");

	private final Path folder;

	Prompts(Path folder) {
		this.folder = folder;
	}

	/** Doldurulmamış yer kalırsa hata verir; yapay zekâya eksik bilgi gitmez. */
	String fill(String name, Map<String, String> values) {
		Matcher places = PLACE.matcher(read(name));
		// Tek geçişte doldurulur: React kodundaki {{...}} yazıları doldurulacak yer sanılmaz
		return places.replaceAll(place -> {
			String value = values.get(place.group(1));
			if (value == null) {
				throw new IllegalArgumentException(name + " içinde doldurulmayan yer: " + place.group(1));
			}
			return Matcher.quoteReplacement(value);
		});
	}

	private String read(String name) {
		try {
			return Files.readString(folder.resolve(name + ".md"));
		} catch (IOException exception) {
			throw new UncheckedIOException("Prompt okunamadı: " + name, exception);
		}
	}

}
