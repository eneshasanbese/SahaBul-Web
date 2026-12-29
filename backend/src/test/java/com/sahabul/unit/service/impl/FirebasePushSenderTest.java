package com.sahabul.unit.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseOptions;
import com.sahabul.config.FirebaseProperties;
import com.sahabul.service.impl.FirebasePushSenderImpl;
import com.sahabul.service.interfaces.IPushSender;
import com.sahabul.service.interfaces.IPushSender.Push;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.skyscreamer.jsonassert.JSONAssert;

/** İstekler internete çıkmaz; FCM'nin yerine {@link FakeFcm} cevap verir. */
class FirebasePushSenderTest {

	private final FakeFcm fcm = new FakeFcm();

	private Locale computerLanguage;

	private IPushSender pushSender;

	/** Uygulama açılırken dili {@code Locale.ROOT} yapar; burada uygulama açılmadığı için bunu test yapar. */
	@BeforeEach
	void createSender() {
		computerLanguage = Locale.getDefault();
		Locale.setDefault(Locale.ROOT);

		// Bir saat geçerli, uydurma bir Google anahtarı
		AccessToken accessToken = new AccessToken("test", Date.from(Instant.now().plusSeconds(3600)));
		pushSender = new FirebasePushSenderImpl(FirebaseOptions.builder()
				.setCredentials(GoogleCredentials.create(accessToken))
				.setProjectId("ornek-proje")
				.setHttpTransport(fcm));
	}

	@AfterEach
	void restoreLanguage() {
		Locale.setDefault(computerLanguage);
	}

	// Gönderim

	@Test
	@DisplayName("Telefon bildirimi FCM'nin istediği biçimde ve yüksek öncelikle gönderilir (FR-56)")
	void sendsExpectedRequest() throws Exception {
		Push push = new Push("telefon-1", "Rezervasyonun kesinleşti", "Merkez Halı Saha · A Sahası, Cmt 26 Ara, 21:00",
				Map.of("notificationId", "11", "targetType", "BOOKING", "targetId", "40"));

		pushSender.send(List.of(push));

		assertThat(fcm.addresses).containsExactly("https://fcm.googleapis.com/v1/projects/ornek-proje/messages:send");
		// true: fazladan alan gelirse test başarısız olur
		JSONAssert.assertEquals("""
				{"message": {
				  "fid": "telefon-1",
				  "notification": {
				    "title": "Rezervasyonun kesinleşti",
				    "body": "Merkez Halı Saha · A Sahası, Cmt 26 Ara, 21:00"
				  },
				  "data": {"notificationId": "11", "targetType": "BOOKING", "targetId": "40"},
				  "android": {"priority": "high"}
				}}
				""", fcm.bodies.getFirst(), true);
	}

	@Test
	@DisplayName("Yalnız FCM'nin geçersiz dediği anahtar geri döner (FR-56)")
	void returnsOnlyUnregisteredTokens() {
		// Son ikisi başka hatalar alır; bu hatalar anahtarın silinmesini gerektirmez
		Set<String> unregistered = pushSender.send(List.of(
				push("telefon-1"), push("UNREGISTERED"), push("INVALID_ARGUMENT"), push("SENDER_ID_MISMATCH")));

		assertThat(unregistered).containsExactly("UNREGISTERED");
	}

	@Test
	@DisplayName("FCM tek çağrıda 500 mesaj alır, 501 mesajın hepsi yine de gönderilir (FR-56)")
	void sendsMoreThanFiveHundred() {
		List<Push> pushes = new ArrayList<>();
		for (int number = 1; number <= 501; number++) {
			pushes.add(push("telefon-" + number));
		}

		pushSender.send(pushes);

		assertThat(fcm.bodies).hasSize(501);
	}

	@Test
	@DisplayName("FCM'ye bağlanmak için 5, cevabı için 10 saniye beklenir (FR-56)")
	void limitsWaitingTime() {
		pushSender.send(List.of(push("telefon-1")));

		assertThat(fcm.connectTimeoutMillis).isEqualTo(5_000);
		assertThat(fcm.readTimeoutMillis).isEqualTo(10_000);
	}

	// Ayar

	@Test
	@DisplayName("Firebase ayarı boşsa uygulama çalışır, telefon bildirimi gönderilmez (FR-56)")
	void worksWithoutCredentials() {
		IPushSender senderWithoutCredentials = new FirebasePushSenderImpl(new FirebaseProperties(""));

		assertThat(senderWithoutCredentials.send(List.of(push("telefon-1")))).isEmpty();
	}

	@Test
	@DisplayName("Firebase'in verdiği biçimdeki anahtar kabul edilir (FR-56)")
	void acceptsServiceAccount() throws Exception {
		FirebaseProperties properties = new FirebaseProperties(base64(serviceAccountJson()));

		assertDoesNotThrow(() -> new FirebasePushSenderImpl(properties));
	}

	@ParameterizedTest
	@ValueSource(strings = {"%%%", "gizli değer", "{}", "{\"type\": \"service_account\"}"})
	@DisplayName("Firebase ayarı bozuksa uygulama açılmaz; hata ayarın adını yazar, değerini yazmaz (FR-56)")
	void rejectsBrokenCredentials(String value) {
		// {} ile başlayan değerler düzgün Base64'tür ama içlerindeki JSON eksiktir
		String credentials = value.startsWith("{") ? base64(value) : value;

		IllegalStateException error = assertThrows(IllegalStateException.class,
				() -> new FirebasePushSenderImpl(new FirebaseProperties(credentials)));

		assertThat(error).hasMessageContaining("FIREBASE_CREDENTIALS_BASE64");
		assertThat(error).hasMessageNotContaining(credentials);
		// Asıl hata da loga yazılmaz; içinde değerin bir parçası olabilir
		assertThat(error).hasNoCause();
	}

	// Yardımcılar

	private Push push(String token) {
		return new Push(token, "Başlık", "Açıklama", Map.of("targetId", "7"));
	}

	private String base64(String text) {
		return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
	}

	/** Firebase konsolundan inen dosyanın benzeri; içindeki anahtar o anda üretilir, hiçbir yerde geçerli değildir. */
	private String serviceAccountJson() throws Exception {
		byte[] privateKey = KeyPairGenerator.getInstance("RSA").generateKeyPair().getPrivate().getEncoded();
		return """
				{
				  "type": "service_account",
				  "project_id": "ornek-proje",
				  "private_key_id": "1",
				  "private_key": "-----BEGIN PRIVATE KEY-----\\n%s\\n-----END PRIVATE KEY-----\\n",
				  "client_email": "ornek@example.com",
				  "client_id": "1"
				}
				""".formatted(Base64.getEncoder().encodeToString(privateKey));
	}

	/** Gelen istekleri saklar. Anahtar bir FCM hata kodunun adıysa o hatayı, değilse başarılı cevabı verir. */
	private static class FakeFcm extends MockHttpTransport {

		private static final List<String> ERROR_CODES = List.of("UNREGISTERED", "INVALID_ARGUMENT", "SENDER_ID_MISMATCH");

		private final List<String> addresses = new CopyOnWriteArrayList<>();

		private final List<String> bodies = new CopyOnWriteArrayList<>();

		private volatile int connectTimeoutMillis;

		private volatile int readTimeoutMillis;

		@Override
		public LowLevelHttpRequest buildRequest(String method, String address) {
			return new MockLowLevelHttpRequest(address) {

				@Override
				public void setTimeout(int connectTimeout, int readTimeout) {
					connectTimeoutMillis = connectTimeout;
					readTimeoutMillis = readTimeout;
				}

				@Override
				public LowLevelHttpResponse execute() throws IOException {
					addresses.add(address);
					bodies.add(getContentAsString());
					return answer(getContentAsString());
				}

			};
		}

		private MockLowLevelHttpResponse answer(String body) {
			MockLowLevelHttpResponse response = new MockLowLevelHttpResponse();
			response.setContentType("application/json");
			for (String errorCode : ERROR_CODES) {
				if (body.contains(errorCode)) {
					response.setStatusCode(400);
					return response.setContent("""
							{"error": {"status": "INVALID_ARGUMENT", "message": "Hata", "details": [{
							  "@type": "type.googleapis.com/google.firebase.fcm.v1.FcmError",
							  "errorCode": "%s"
							}]}}
							""".formatted(errorCode));
				}
			}
			return response.setContent("{\"name\": \"projects/ornek-proje/messages/1\"}");
		}

	}

}
