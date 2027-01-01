package com.sahabul.agent;

import com.sahabul.agent.Answers.Comments;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** AI Agent aşamasını başlatır, raporu yazar; yayın yapılmamalıysa hatayla biter. */
public class AgentMain {

	private static final String KEY_NAME = "GEMINI_API_KEY";

	public static void main(String[] args) throws IOException {
		Path root = findProject();
		run(root, Gemini.ADDRESS, readKey(root));
	}

	static void run(Path root, String address, String apiKey) {
		Path docs = Path.of(System.getenv().getOrDefault("SAHABUL_DOCS", root.resolve("../SahaBul/docs").toString()));

		Budget budget = new Budget(Limits.DEFAULT, Clock.systemUTC());
		Gemini gemini = new Gemini(address, apiKey, budget, Duration.ofSeconds(10));
		Prompts prompts = new Prompts(root.resolve("backend/src/test/resources/agent"));
		AgentFiles files = new AgentFiles(root);
		ChangeGuard guard = new ChangeGuard(root);
		String rejectedTests = System.getenv().getOrDefault("REJECTED_TESTS", "");

		Outcome outcome = new Agent(new ProjectFiles(root, docs), files, prompts, gemini, new MavenTestRunner(root),
				budget, rejectedTests).run();
		addComments(outcome, prompts, gemini);
		outcome.notes.addAll(gemini.usage().notes());
		List<String> changes = guard.unexpectedChanges(files.written());
		if (!changes.isEmpty()) {
			outcome.stopReasons.add("İzinli klasörlerin dışında değişen dosya var: " + String.join(", ", changes));
		}

		LocalDateTime time = LocalDateTime.now(ZoneId.of("Europe/Istanbul"));
		String report = files.saveReport(Report.fileName(time),
				Report.write(outcome, budget, gemini.usage(), time));
		System.out.println("Rapor: " + report);
		if (!outcome.passed()) {
			throw new IllegalStateException("AI Agent aşaması düştü: " + String.join("; ", outcome.stopReasons));
		}
	}

	/** Testlerin sonucu belli olduktan sonra yalnız yorum alınamazsa aşama düşmez. */
	private static void addComments(Outcome outcome, Prompts prompts, Model model) {
		try {
			String prompt = prompts.fill("4-write-report", Map.of("results", Report.results(outcome)));
			outcome.comments = model.ask(prompt, "4-write-report", Comments.class);
		} catch (Model.ModelException | Budget.LimitReachedException exception) {
			outcome.notes.add("Yapay zekânın yorumu alınamadı: " + exception.getMessage());
		}
	}

	/** Komut backend/ veya ai-agent/ içinden başlatılabilir. */
	private static Path findProject() {
		Path folder = Path.of("").toAbsolutePath();
		while (!Files.exists(folder.resolve("ai-agent/pom.xml"))) {
			folder = folder.getParent();
			if (folder == null) {
				throw new IllegalStateException("Ajan SahaBul-Web klasörünün içinde çalıştırılmalı");
			}
		}
		return folder;
	}

	/** Anahtar ortam değişkeninden, yoksa backend/.env dosyasının yalnız bu satırından okunur. */
	private static String readKey(Path root) throws IOException {
		String key = System.getenv(KEY_NAME);
		Path file = root.resolve("backend/.env");
		if ((key == null || key.isBlank()) && Files.exists(file)) {
			try (Stream<String> lines = Files.lines(file)) {
				key = lines.filter(line -> line.startsWith(KEY_NAME + "="))
					.map(line -> line.substring(KEY_NAME.length() + 1).strip())
					.findFirst()
					.orElse("");
			}
		}
		if (key == null || key.isBlank()) {
			throw new IllegalStateException(KEY_NAME + " yok. backend/.env dosyasına ekleyin.");
		}
		return key;
	}

}
