package com.sahabul.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sahabul.agent.Answers.WrittenTest;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Gerçek Gemini yerine, bu bilgisayarda açılan küçük bir sunucuyla çalışır. */
class GeminiTest {

	private static final String GOOD_ANSWER = """
			{"candidates": [{"content": {"parts": [
				{"text": "düşünüyorum", "thought": true},
				{"text": "{\\"code\\": \\"class A\\", "}, {"text": "\\"explanation\\": \\"ı\\"}"}]}}],
			 "usageMetadata": {"promptTokenCount": 100, "totalTokenCount": 120}}""";

	private static final String DAILY_LIMIT = "429 {\"error\": {\"message\": \"Quota\", \"details\": [{\"quotaId\": \"RequestsPerDay\"}]}}";

	private final Deque<String> answers = new ArrayDeque<>();

	private final List<String> requests = new ArrayList<>();

	private final Budget budget = new Budget(new Limits(5, 3, Duration.ofMinutes(1)), Clock.systemUTC());

	private HttpServer server;

	private Gemini gemini;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/", exchange -> {
			requests.add(exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("x-goog-api-key") + " "
					+ new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			// Cevaplar "200 gövde" biçiminde sıraya konur
			String[] answer = answers.remove().split(" ", 2);
			byte[] body = answer[1].getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(Integer.parseInt(answer[0]), body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();
		gemini = new Gemini("http://localhost:" + server.getAddress().getPort(), "anahtar", budget, Duration.ZERO);
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	@Test
	@DisplayName("Cevabın parçaları birleştirilir, düşünme notu atlanır, token sayılır")
	void readsAnswer() {
		answers.add("200 " + GOOD_ANSWER);

		WrittenTest written = gemini.ask("soru", "2-write-test", WrittenTest.class);

		assertThat(written).isEqualTo(new WrittenTest("class A", "ı"));
		assertThat(gemini.usage()).isEqualTo(new Usage(List.of(Gemini.MODEL), 120, 100));
	}

	@Test
	@DisplayName("Anahtar adrese yazılmaz, başlıkta gönderilir")
	void sendsKeyInHeader() {
		answers.add("200 " + GOOD_ANSWER);

		gemini.ask("soru", "2-write-test", WrittenTest.class);

		assertThat(requests).singleElement().asString()
			.startsWith("/models/gemini-3.5-flash-lite:generateContent anahtar ")
			.contains("\"soru\"", "responseJsonSchema");
	}

	@Test
	@DisplayName("Geçici hatada ve bozuk cevapta yeniden denenir")
	void retries() {
		answers.add("503 {}");
		answers.add("200 {\"candidates\": []}");
		answers.add("200 " + GOOD_ANSWER);

		assertThat(gemini.ask("soru", "2-write-test", WrittenTest.class).code()).isEqualTo("class A");
		assertThat(budget.requests()).isEqualTo(3);
	}

	@Test
	@DisplayName("Anahtar yanlışsa yeniden denenmez")
	void stopsOnWrongKey() {
		answers.add("400 {\"error\": {\"message\": \"API key not valid\"}}");

		assertThatThrownBy(() -> gemini.ask("soru", "2-write-test", WrittenTest.class))
			.isInstanceOf(Model.ModelException.class)
			.hasMessageContaining("API key not valid");
		assertThat(requests).hasSize(1);
	}

	@Test
	@DisplayName("Ana modelin günlük sınırı dolduysa beklenmez, yedek modele geçilir ve rapora yazılır")
	void usesBackupModel() {
		answers.add(DAILY_LIMIT);
		answers.add("200 " + GOOD_ANSWER);

		assertThat(gemini.ask("soru", "2-write-test", WrittenTest.class).code()).isEqualTo("class A");

		assertThat(requests.get(1)).startsWith("/models/gemini-3.1-flash-lite:generateContent");
		assertThat(gemini.usage().models()).containsExactly(Gemini.BACKUP_MODEL);
		assertThat(gemini.usage().notes()).singleElement().asString().contains("yedek modele geçildi");
	}

	@Test
	@DisplayName("Yedek modele geçildikten sonraki sorular da ona gönderilir")
	void staysOnBackupModel() {
		answers.addAll(List.of("404 {}", "200 " + GOOD_ANSWER, "200 " + GOOD_ANSWER));

		gemini.ask("soru", "2-write-test", WrittenTest.class);
		gemini.ask("soru", "2-write-test", WrittenTest.class);

		assertThat(requests.get(2)).startsWith("/models/gemini-3.1-flash-lite:");
	}

	@Test
	@DisplayName("En büyük istek dakikalık sınıra yaklaşınca rapora uyarı yazılır")
	void warnsAboutLargeRequest() {
		assertThat(new Usage(List.of(Gemini.MODEL), 300_000, 200_000).notes()).isEmpty();
		assertThat(new Usage(List.of(Gemini.MODEL), 300_000, 200_001).notes()).singleElement().asString()
			.contains("200001 token");
	}

	@Test
	@DisplayName("İki modelin de günlük sınırı dolduysa beklenmez, nedeni yazılır")
	void stopsOnDailyLimit() {
		answers.addAll(List.of(DAILY_LIMIT, DAILY_LIMIT));

		assertThatThrownBy(() -> gemini.ask("soru", "2-write-test", WrittenTest.class))
			.hasMessageContaining("günlük sınır doldu");
		assertThat(requests).hasSize(2);
	}

	@Test
	@DisplayName("İstek sınırı dolunca yeni istek gönderilmez")
	void stopsAtRequestLimit() {
		answers.addAll(List.of("503 {}", "503 {}", "503 {}", "200 " + GOOD_ANSWER));

		assertThatThrownBy(() -> gemini.ask("soru", "2-write-test", WrittenTest.class))
			.isInstanceOf(Budget.LimitReachedException.class);
		assertThat(requests).hasSize(3);
	}

}
