package com.sahabul.agent;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Google Gemini API'sine istek gönderir. Geçici hatada bekleyip yeniden dener; ana model yine cevap vermezse
 * yedek modele geçer. Ücretsiz kullanım sınırları her model için ayrıdır.
 */
class Gemini implements Model {

	static final String ADDRESS = "https://generativelanguage.googleapis.com/v1beta";

	static final String MODEL = "gemini-3.5-flash-lite";

	static final String BACKUP_MODEL = "gemini-3.1-flash-lite";

	private static final int MAX_TRIES = 4;

	private static final int MODEL_NOT_FOUND = 404;

	private static final Duration LONGEST_ANSWER = Duration.ofMinutes(3);

	private final JsonMapper json = JsonMapper.builder().build();

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

	private final String address;

	private final String apiKey;

	private final Budget budget;

	/** İlk yeniden denemeden önceki bekleme; her denemede iki katına çıkar. */
	private final Duration firstWait;

	private String model = MODEL;

	private final Set<String> usedModels = new LinkedHashSet<>();

	private int usedTokens;

	private int largestRequest;

	Gemini(String address, String apiKey, Budget budget, Duration firstWait) {
		this.address = address;
		this.apiKey = apiKey;
		this.budget = budget;
		this.firstWait = firstWait;
	}

	@Override
	public <T> T ask(String prompt, String schema, Class<T> answerType) {
		String body = requestBody(prompt, schema);
		String problem = "";
		for (int attempt = 1; attempt <= MAX_TRIES; attempt++) {
			if (attempt > 1) {
				System.out.println("  Gemini yeniden denenecek: " + problem);
			}
			budget.useRequest();
			Duration wait = firstWait.multipliedBy(1L << (attempt - 1));
			try {
				HttpResponse<String> response = send(body);
				if (response.statusCode() == 200) {
					T answer = json.readValue(answerText(json.readTree(response.body())), answerType);
					usedModels.add(model);
					return answer;
				}
				problem = errorText(response);
				if (response.statusCode() == MODEL_NOT_FOUND || problem.contains("PerDay")) {
					break;
				}
				if (!canRetry(response.statusCode())) {
					// Anahtar veya istek yanlışsa yedek model de cevap vermez
					throw new ModelException("Gemini cevap vermedi: " + problem);
				}
				wait = longer(wait, askedWait(response.body()));
			} catch (JacksonException exception) {
				problem = "cevap beklenen biçimde değil";
			} catch (IOException exception) {
				problem = "bağlantı hatası: " + exception.getMessage();
			}
			if (attempt < MAX_TRIES) {
				pause(wait);
			}
		}
		if (model.equals(BACKUP_MODEL)) {
			throw new ModelException("Gemini cevap vermedi: " + problem);
		}
		System.out.println("  Yedek modele geçiliyor: " + problem);
		model = BACKUP_MODEL;
		return ask(prompt, schema, answerType);
	}

	Usage usage() {
		return new Usage(List.copyOf(usedModels), usedTokens, largestRequest);
	}

	private String requestBody(String prompt, String schema) {
		return json.writeValueAsString(Map.of(
				"contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))),
				"generationConfig", Map.of(
						"responseMimeType", "application/json",
						"responseJsonSchema", readSchema(schema),
						"thinkingConfig", Map.of("thinkingLevel", "HIGH"))));
	}

	private JsonNode readSchema(String name) {
		try (InputStream file = Gemini.class.getResourceAsStream("/schemas/" + name + ".json")) {
			return json.readTree(file);
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	private HttpResponse<String> send(String body) throws IOException {
		HttpRequest request = HttpRequest.newBuilder(URI.create(address + "/models/" + model + ":generateContent"))
			.header("Content-Type", "application/json")
			// Anahtar adrese değil başlığa yazılır; adresler loglara düşebilir
			.header("x-goog-api-key", apiKey)
			.timeout(longer(Duration.ofMillis(1), shorter(LONGEST_ANSWER, budget.remaining())))
			.POST(HttpRequest.BodyPublishers.ofString(body))
			.build();
		try {
			return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new IOException("istek durduruldu", exception);
		}
	}

	private String answerText(JsonNode response) {
		JsonNode usage = response.path("usageMetadata");
		usedTokens += usage.path("totalTokenCount").asInt(0);
		largestRequest = Math.max(largestRequest, usage.path("promptTokenCount").asInt(0));
		StringBuilder text = new StringBuilder();
		for (JsonNode part : response.path("candidates").path(0).path("content").path("parts")) {
			// Modelin düşünme notları cevabın parçası değildir
			if (!part.path("thought").asBoolean(false)) {
				text.append(part.path("text").asString(""));
			}
		}
		return text.toString();
	}

	/** 429: sınır aşıldı, 408 ve 5xx: geçici arıza. Diğer hatalar yeniden denemeyle düzelmez. */
	private static boolean canRetry(int status) {
		return status == 429 || status == 408 || status >= 500;
	}

	private String errorText(HttpResponse<String> response) {
		String message;
		try {
			message = json.readTree(response.body()).path("error").path("message").asString("");
		} catch (JacksonException exception) {
			message = "";
		}
		String daily = response.body().contains("PerDay") ? " (günlük sınır doldu: PerDay)" : "";
		return "HTTP " + response.statusCode() + daily + " " + message.lines().findFirst().orElse("");
	}

	/** Gemini 429 cevabında ne kadar beklenmesini istediğini "retryDelay": "34s" diye yazabilir. */
	private Duration askedWait(String body) {
		try {
			for (JsonNode detail : json.readTree(body).path("error").path("details")) {
				String delay = detail.path("retryDelay").asString("");
				if (delay.matches("[0-9.]+s")) {
					return Duration.ofSeconds((long) Math.ceil(Double.parseDouble(delay.replace("s", ""))));
				}
			}
		} catch (JacksonException exception) {
			// Gövde JSON değilse kendi bekleme süremiz kullanılır
		}
		return Duration.ZERO;
	}

	private void pause(Duration wait) {
		try {
			Thread.sleep(longer(Duration.ZERO, shorter(wait, budget.remaining())));
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new ModelException("Bekleme durduruldu");
		}
	}

	private static Duration longer(Duration first, Duration second) {
		return first.compareTo(second) >= 0 ? first : second;
	}

	private static Duration shorter(Duration first, Duration second) {
		return first.compareTo(second) <= 0 ? first : second;
	}

}
