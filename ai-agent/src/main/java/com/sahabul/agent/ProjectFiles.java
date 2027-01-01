package com.sahabul.agent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Yapay zekâya gösterilecek dosyaları okur. Yalnız kaynak kod, testler ve gereksinimler okunur; .env ve ayar dosyaları
 * bu listelere hiç girmez.
 */
class ProjectFiles {

	static final String TESTS = "backend/src/test/java/com/sahabul";

	private static final String BACKEND = "backend/src/main/java";

	private static final String WEB = "web/src";

	private static final Pattern IMPORTS = Pattern.compile("(?m)^(import|package) .*\\R");

	/** Satır başı boşlukları ve boş satırlar. */
	private static final Pattern SPACES = Pattern.compile("(?m)^\\s+");

	private static final Pattern TEST_NAME = Pattern.compile("@DisplayName\\(\\s*\"(.*?)\"\\s*\\)");

	private static final Pattern REQUIREMENT_NUMBER = Pattern.compile("FR-\\d+");

	/** Benzer testlerden en çok bu kadarı gösterilir; istek Gemini'nin sınırına yaklaşmasın. */
	private static final int SIMILAR_TESTS = 8;

	private final Path root;

	private final Path docs;

	ProjectFiles(Path root, Path docs) {
		this.root = root;
		this.docs = docs;
	}

	/** İşlevsel gereksinimler ve onların "Kural N" diye andığı temel kurallar. */
	String requirements() {
		return section(readFile(docs.resolve("01-project-overview.md")), "## 4. Temel kurallar") + "\n"
				+ readFile(docs.resolve("02-functional-requirements.md"));
	}

	/** Numarası verilen gereksinimlerin tamamı; tek cümlelik alıntı, kuralın ayrıntısını gizleyebilir. */
	String requirement(String numbers) {
		String all = readFile(docs.resolve("02-functional-requirements.md"));
		return REQUIREMENT_NUMBER.matcher(numbers).results()
			.map(number -> Pattern
				.compile("(?ms)^- \\*\\*" + number.group() + "\\*\\*.*?(?=^- \\*\\*FR-|^#|\\z)")
				.matcher(all))
			.filter(Matcher::find)
			.map(Matcher::group)
			.collect(Collectors.joining());
	}

	/** Backend'in bütün kodu. */
	String backendCode() {
		return code(BACKEND);
	}

	/** Web arayüzünün bütün kodu. */
	String webCode() {
		return code(WEB);
	}

	/** Gemini'nin dakikalık ücretsiz sınırına sığması için import satırları ve girintiler çıkarılır. */
	private String code(String folder) {
		return sourceFiles().entrySet().stream()
			.filter(file -> file.getKey().startsWith(folder + "/"))
			.map(file -> show(file.getKey(), withoutSpaces(file.getValue())))
			.collect(Collectors.joining("\n"));
	}

	private static String withoutSpaces(String code) {
		return SPACES.matcher(IMPORTS.matcher(code).replaceAll("")).replaceAll("");
	}

	/** Mevcut testlerin yalnız dosya adları ve ne sınadıkları. */
	String existingTests() {
		StringBuilder text = new StringBuilder();
		testFiles().forEach((path, code) -> {
			text.append(path.substring(TESTS.length() + 1)).append('\n');
			TEST_NAME.matcher(code).results().forEach(name -> text.append("- ").append(name.group(1)).append('\n'));
		});
		return text.toString();
	}

	/**
	 * Önerilen teste en yakın mevcut testlerin kodu: önerinin nedeninde ve örneğinde adı geçenler, sonra aynı gereksinimi
	 * sınayanlar. Ajanın önceki testleri de buna girer. Web sayfasının akışını backend testi sınamış sayılmaz.
	 */
	String similarTests(Gap gap) {
		Map<String, String> tests = testFiles();
		tests.keySet().removeIf(path -> path.startsWith(TESTS + "/support/")
				|| path.startsWith(TESTS + "/e2e/") != gap.type().equals("e2e"));
		List<String> numbers = REQUIREMENT_NUMBER.matcher(gap.requirement()).results().map(MatchResult::group).toList();

		Stream<String> named = tests.keySet().stream()
			.filter(path -> hasWord(gap.reason() + " " + gap.exampleTest(), className(path)));
		Stream<String> sameRule = tests.keySet().stream()
			.filter(path -> TEST_NAME.matcher(tests.get(path)).results()
				.anyMatch(name -> numbers.stream().anyMatch(number -> hasWord(name.group(1), number))));
		return Stream.concat(named, sameRule)
			.distinct()
			.limit(SIMILAR_TESTS)
			.map(path -> show(path, withoutSpaces(tests.get(path))))
			.collect(Collectors.joining("\n"));
	}

	private static String className(String path) {
		return path.substring(path.lastIndexOf('/') + 1, path.length() - ".java".length());
	}

	/** "FR-2" ararken "FR-22" bulunmaz. */
	private static boolean hasWord(String text, String word) {
		return Pattern.compile("\\b" + Pattern.quote(word) + "\\b").matcher(text).find();
	}

	String supportCode() {
		return testFiles().entrySet().stream()
			.filter(file -> file.getKey().startsWith(TESTS + "/support/"))
			.map(file -> show(file.getKey(), file.getValue()))
			.collect(Collectors.joining("\n"));
	}

	/** Test yazma kuralları AGENTS.md'den alınır, prompt'ta tekrar edilmez. */
	String testRules(String type) {
		String agents = readFile(root.resolve("AGENTS.md"));
		String rules = section(agents, "### Yazım");
		return type.equals("e2e") ? rules + "\n" + section(agents, "### E2E testleri") : rules;
	}

	/** Yapay zekânın istediği kaynak dosyalar. Listede olmayan yol yok sayılır, böylece başka dosya okutulamaz. */
	String show(List<String> paths) {
		Map<String, String> files = sourceFiles();
		return paths.stream()
			.filter(files::containsKey)
			.distinct()
			.limit(6)
			.map(path -> show(path, files.get(path)))
			.collect(Collectors.joining("\n"));
	}

	/** Entity ve enum'lar; test yazan, alan ve metot adlarını tahmin etmesin diye her zaman verilir. */
	String dataClasses() {
		return readAll(BACKEND, ".java").entrySet().stream()
			.filter(file -> file.getKey().contains("/entity/") || file.getKey().contains("/enums/"))
			.map(file -> show(file.getKey(), withoutSpaces(file.getValue())))
			.collect(Collectors.joining("\n"));
	}

	/** Sayfalarda data-testid verilen satırlar; E2E testi yazan, öğe adını tahmin etmesin. */
	String testIds() {
		return readAll(WEB, ".tsx").entrySet().stream()
			.flatMap(file -> file.getValue().lines()
				.filter(line -> line.contains("data-testid") || line.contains("testId"))
				.map(line -> file.getKey() + ": " + line.strip()))
			.collect(Collectors.joining("\n"));
	}

	/** İstenen örnek test yoksa aynı türden, tercihen aynı konudan bir test verilir. */
	String exampleTest(Gap gap) {
		Map<String, String> tests = testFiles();
		String folder = TESTS + "/" + gap.type() + "/";
		String path = Stream.of(gap.exampleTest(), TESTS + "/" + gap.exampleTest())
			.filter(tests::containsKey)
			.filter(name -> name.startsWith(folder))
			.findFirst()
			.or(() -> firstTest(tests, folder + gap.topic() + "/"))
			.or(() -> firstTest(tests, folder))
			.orElseThrow(() -> new IllegalStateException("Örnek test yok: " + folder));
		return show(path, tests.get(path));
	}

	boolean hasTestClass(String className) {
		return testFiles().keySet().stream().anyMatch(path -> path.endsWith("/" + className + ".java"));
	}

	private static Optional<String> firstTest(Map<String, String> tests, String folder) {
		return tests.keySet().stream().filter(path -> path.startsWith(folder)).findFirst();
	}

	private Map<String, String> sourceFiles() {
		Map<String, String> files = readAll(BACKEND, ".java");
		files.putAll(readAll(WEB, ".ts"));
		files.putAll(readAll(WEB, ".tsx"));
		return files;
	}

	private Map<String, String> testFiles() {
		return readAll(TESTS, ".java");
	}

	private Map<String, String> readAll(String folder, String ending) {
		try (Stream<Path> files = Files.walk(root.resolve(folder))) {
			Map<String, String> found = new TreeMap<>();
			files.filter(file -> file.toString().endsWith(ending))
				.forEach(file -> found.put(nameOf(file), readFile(file)));
			return found;
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	private String nameOf(Path file) {
		return root.relativize(file).toString().replace('\\', '/');
	}

	private static String show(String path, String code) {
		return "### " + path + "\n" + code;
	}

	/** Başlıktan, aynı veya daha üst düzeydeki sonraki başlığa kadar olan bölüm. */
	private static String section(String text, String heading) {
		int level = heading.indexOf(' ');
		Matcher found = Pattern
			.compile("(?ms)^" + Pattern.quote(heading) + "\\s*$.*?(?=^#{1," + level + "} |\\z)")
			.matcher(text);
		if (!found.find()) {
			throw new IllegalStateException("Bölüm bulunamadı: " + heading);
		}
		return found.group();
	}

	private static String readFile(Path file) {
		try {
			return Files.readString(file).replace("\r\n", "\n");
		} catch (IOException exception) {
			throw new UncheckedIOException("Dosya okunamadı: " + file, exception);
		}
	}

}
