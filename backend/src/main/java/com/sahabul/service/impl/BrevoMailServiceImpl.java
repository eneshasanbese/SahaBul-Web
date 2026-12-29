package com.sahabul.service.impl;

import com.sahabul.config.MailProperties;
import com.sahabul.exception.MailDeliveryException;
import com.sahabul.service.interfaces.IMailService;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** E-postayı Brevo'nun HTTPS API'siyle gönderir; Render'ın ücretsiz planı SMTP'ye izin vermez. */
@Service
public class BrevoMailServiceImpl implements IMailService {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

	private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

	private static final String SENDER_NAME = "SahaBul";

	private final MailProperties mailProperties;

	private final RestClient client;

	public BrevoMailServiceImpl(MailProperties mailProperties) {
		HttpClient httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(READ_TIMEOUT);

		this.mailProperties = mailProperties;
		this.client = RestClient.builder().requestFactory(requestFactory).baseUrl(mailProperties.baseUrl()).build();
	}

	// Brevo'nun beklediği JSON

	private record Sender(String name, String email) {
	}

	private record Recipient(String email) {
	}

	private record MailRequest(Sender sender, List<Recipient> to, String subject, String textContent) {
	}

	@Override
	public void send(String to, String subject, String text) {
		Sender sender = new Sender(SENDER_NAME, mailProperties.from());
		MailRequest request = new MailRequest(sender, List.of(new Recipient(to)), subject, text);
		try {
			client.post()
					.uri("/v3/smtp/email")
					.header("api-key", mailProperties.apiKey())
					.contentType(MediaType.APPLICATION_JSON)
					.body(request)
					.retrieve()
					.toBodilessEntity();
		} catch (RestClientException exception) {
			throw new MailDeliveryException(exception);
		}
	}

}
