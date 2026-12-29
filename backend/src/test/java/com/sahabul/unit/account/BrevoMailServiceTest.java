package com.sahabul.unit.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sahabul.config.MailProperties;
import com.sahabul.exception.MailDeliveryException;
import com.sahabul.service.impl.BrevoMailServiceImpl;
import com.sahabul.service.interfaces.IMailService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;

/** Gerçek Brevo yerine bu bilgisayarda açılan küçük bir sunucuya istek gönderir. */
class BrevoMailServiceTest {

	private HttpServer server;

	private IMailService mailService;

	// Sahte sunucunun vereceği cevap
	private int responseStatus = 201;

	private long responseDelayMillis = 0;

	// Sahte sunucuya gelen istek
	private String receivedMethod;

	private String receivedApiKey;

	private String receivedBody;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/v3/smtp/email", this::answer);
		server.start();

		String address = "http://localhost:" + server.getAddress().getPort();
		mailService = new BrevoMailServiceImpl(new MailProperties("test-anahtari", "gonderen@example.com", address));
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	@Test
	@DisplayName("E-posta Brevo'nun istediği biçimde gönderilir (FR-04)")
	void sendsExpectedRequest() throws Exception {
		mailService.send("oyuncu@example.com", "Konu", "Kodun: 012345 ğüşıöç");

		assertThat(receivedMethod).isEqualTo("POST");
		assertThat(receivedApiKey).isEqualTo("test-anahtari");
		// true: fazladan alan gelirse test başarısız olur
		JSONAssert.assertEquals("""
				{
				  "sender": {"name": "SahaBul", "email": "gonderen@example.com"},
				  "to": [{"email": "oyuncu@example.com"}],
				  "subject": "Konu",
				  "textContent": "Kodun: 012345 ğüşıöç"
				}
				""", receivedBody, true);
	}

	@Test
	@DisplayName("Brevo isteği reddederse e-posta gönderilemedi sayılır (FR-04)")
	void failsWhenBrevoRejects() {
		responseStatus = 401;

		assertThrows(MailDeliveryException.class, () -> mailService.send("oyuncu@example.com", "Konu", "Metin"));
	}

	@Test
	@DisplayName("Brevo 10 saniyede cevap vermezse e-posta gönderilemedi sayılır (FR-04)")
	void failsWhenBrevoIsSlow() {
		responseDelayMillis = 12_000;

		assertThrows(MailDeliveryException.class, () -> mailService.send("oyuncu@example.com", "Konu", "Metin"));
	}

	@Test
	@DisplayName("Brevo'ya bağlanılamazsa e-posta gönderilemedi sayılır (FR-04)")
	void failsWhenBrevoIsUnreachable() {
		server.stop(0);

		assertThrows(MailDeliveryException.class, () -> mailService.send("oyuncu@example.com", "Konu", "Metin"));
	}

	// Yardımcılar

	private void answer(HttpExchange exchange) throws IOException {
		receivedMethod = exchange.getRequestMethod();
		receivedApiKey = exchange.getRequestHeaders().getFirst("api-key");
		receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		try {
			Thread.sleep(responseDelayMillis);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		}
		// -1: cevabın gövdesi yok
		exchange.sendResponseHeaders(responseStatus, -1);
		exchange.close();
	}

}
