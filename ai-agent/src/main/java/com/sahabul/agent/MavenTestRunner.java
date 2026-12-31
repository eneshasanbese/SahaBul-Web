package com.sahabul.agent;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Testleri backend'in kendi Maven komutuyla çalıştırır. */
class MavenTestRunner implements TestRunner {

	private static final Pattern SECRET_NAME = Pattern.compile("KEY|TOKEN|SECRET|PASSWORD|CREDENTIAL|DATABASE");

	/** Yapay zekâya gönderilen hata metni uzamasın. */
	private static final int LONGEST_OUTPUT = 60;

	private final Path backend;

	private final Path target;

	MavenTestRunner(Path root) {
		this.backend = root.resolve("backend").toAbsolutePath().normalize();
		this.target = backend.resolve("target");
	}

	@Override
	public Coverage measure(Duration longest) {
		boolean hasData = Files.exists(target.resolve("jacoco.exec"));
		Run run = hasData ? maven(longest, "test-compile", "jacoco:report") : maven(longest, "test-compile");
		if (run.timedOut()) {
			throw new SetupException("Derleme verilen sürede bitmedi");
		}
		if (!run.succeeded()) {
			throw new SetupException("Proje derlenmedi:\n" + errorLines(run.output()));
		}
		return hasData ? Coverage.read(readXml(target.resolve("site/jacoco/jacoco.xml"))) : Coverage.NONE;
	}

	@Override
	public Result run(String fullClassName, Duration longest) {
		Path report = target.resolve("surefire-reports/TEST-" + fullClassName + ".xml");
		delete(report);
		Run run = maven(longest, "test", "-Dtest=" + fullClassName);
		if (run.timedOut()) {
			return new Result(Status.TIMED_OUT, "Test verilen sürede bitmedi", "");
		}
		if (!Files.exists(report)) {
			return new Result(Status.NOT_COMPILED, errorLines(run.output()), "");
		}
		Result result = readResult(readXml(report));
		if (result.output().contains("npm run build") || result.output().contains("Docker environment")) {
			throw new SetupException(
					"Testler için ortam hazır değil: " + result.output().lines().findFirst().orElse(""));
		}
		return result;
	}

	/** Surefire'ın bir test sınıfı için yazdığı raporu okur. */
	static Result readResult(Document report) {
		Element suite = report.getDocumentElement();
		String logs = texts(suite, "system-out").lines()
			.filter(line -> line.contains(" WARN ") || line.contains(" ERROR ") || line.contains("Exception"))
			.collect(lastLines());
		String problem = texts(suite, "failure") + texts(suite, "error");
		if (!problem.isBlank()) {
			return new Result(Status.FAILED, problem.lines().limit(LONGEST_OUTPUT).collect(Collectors.joining("\n")),
					logs);
		}
		if (!suite.getAttribute("tests").equals("1") || !suite.getAttribute("skipped").equals("0")) {
			return new Result(Status.FAILED, "Test çalışmadı veya atlandı", logs);
		}
		return new Result(Status.PASSED, "", logs);
	}

	private static Collector<String, ?, String> lastLines() {
		return Collectors.collectingAndThen(Collectors.toList(), lines -> String.join("\n",
				lines.subList(Math.max(0, lines.size() - LONGEST_OUTPUT), lines.size())));
	}

	/** Maven'in hata satırları; hiç yoksa çıktının sonu. */
	static String errorLines(String output) {
		List<String> errors = output.lines().filter(line -> line.startsWith("[ERROR]")).limit(LONGEST_OUTPUT).toList();
		return errors.isEmpty() ? output.lines().collect(lastLines()) : String.join("\n", errors);
	}

	private Run maven(Duration longest, String... goals) {
		boolean windows = File.separatorChar == '\\';
		List<String> command = new ArrayList<>(
				windows ? List.of(backend.resolve("mvnw.cmd").toString()) : List.of("sh", "mvnw"));
		command.add("-B");
		command.addAll(List.of(goals));
		try {
			Files.createDirectories(target);
			Path log = target.resolve("agent-run.log");
			ProcessBuilder builder = new ProcessBuilder(command).directory(backend.toFile())
				.redirectErrorStream(true)
				.redirectOutput(log.toFile());
			hideSecrets(builder.environment(), secretNames());
			Process process = builder.start();
			process.getOutputStream().close();
			boolean finished = process.waitFor(Math.max(1, longest.toMillis()), TimeUnit.MILLISECONDS);
			if (!finished) {
				process.descendants().forEach(ProcessHandle::destroyForcibly);
				process.destroyForcibly().waitFor();
			}
			return new Run(finished && process.exitValue() == 0, !finished,
					new String(Files.readAllBytes(log), StandardCharsets.UTF_8));
		} catch (IOException exception) {
			throw new UncheckedIOException("Maven başlatılamadı", exception);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Test durduruldu", exception);
		}
	}

	/**
	 * Testin çalıştığı ortamdan gizli değerleri çıkarır. .env dosyasındaki adlara geçersiz bir değer verilir; ortam
	 * değişkeni dosyadan önce geldiği için test, gerçek veritabanına veya servislere bağlanamaz.
	 */
	static void hideSecrets(Map<String, String> environment, List<String> envFileNames) {
		environment.keySet().removeIf(name -> SECRET_NAME.matcher(name.toUpperCase()).find());
		// Dıştaki Maven'in kendi klasörü içtekine geçmesin
		environment.remove("MAVEN_PROJECTBASEDIR");
		environment.remove("MAVEN_CMD_LINE_ARGS");
		envFileNames.forEach(name -> environment.put(name, "kapali"));
	}

	/** .env dosyasındaki değerlerin yalnız adları. */
	private List<String> secretNames() throws IOException {
		Path file = backend.resolve(".env");
		if (!Files.exists(file)) {
			return List.of();
		}
		try (Stream<String> lines = Files.lines(file)) {
			return lines.filter(line -> line.matches("[A-Z_0-9]+=.*")).map(line -> line.split("=")[0]).toList();
		}
	}

	static Document readXml(Path file) {
		try {
			DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
			// JaCoCo raporunun başındaki report.dtd adresi aranmasın
			builder.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
			return builder.parse(file.toFile());
		} catch (IOException | SAXException | ParserConfigurationException exception) {
			throw new IllegalStateException("Rapor okunamadı: " + file, exception);
		}
	}

	private static String texts(Element parent, String tag) {
		StringBuilder text = new StringBuilder();
		NodeList found = parent.getElementsByTagName(tag);
		for (int i = 0; i < found.getLength(); i++) {
			text.append(found.item(i).getTextContent()).append('\n');
		}
		return text.toString();
	}

	private static void delete(Path file) {
		try {
			Files.deleteIfExists(file);
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	private record Run(boolean succeeded, boolean timedOut, String output) {
	}

}
