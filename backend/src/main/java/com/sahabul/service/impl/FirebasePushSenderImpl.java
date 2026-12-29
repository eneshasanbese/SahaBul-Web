package com.sahabul.service.impl;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import com.sahabul.config.FirebaseProperties;
import com.sahabul.service.interfaces.IPushSender;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** Telefon bildirimini Firebase Cloud Messaging (FCM) ile gönderir. */
@Slf4j
@Service
public class FirebasePushSenderImpl implements IPushSender {

	private static final int CONNECT_TIMEOUT_MILLIS = 5_000;

	private static final int READ_TIMEOUT_MILLIS = 10_000;

	/** {@code sendEach} tek çağrıda en çok bu kadar mesaj alır. */
	private static final int MAX_MESSAGES_PER_CALL = 500;

	/** Firebase ayarı boşsa {@code null}. */
	private final FirebaseMessaging messaging;

	@Autowired
	public FirebasePushSenderImpl(FirebaseProperties firebaseProperties) {
		if (firebaseProperties.credentials().isBlank()) {
			log.warn("FIREBASE_CREDENTIALS_BASE64 boş; telefon bildirimi gönderilmeyecek");
			this.messaging = null;
		} else {
			GoogleCredentials credentials = readCredentials(firebaseProperties.credentials());
			this.messaging = connect(FirebaseOptions.builder().setCredentials(credentials));
		}
	}

	/** Test, FCM'nin yerine kendi cevap vericisini koymak için bunu kullanır. */
	public FirebasePushSenderImpl(FirebaseOptions.Builder options) {
		this.messaging = connect(options);
	}

	private static FirebaseMessaging connect(FirebaseOptions.Builder options) {
		options.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
		options.setReadTimeout(READ_TIMEOUT_MILLIS);
		// Firebase aynı adla ikinci bağlantıya izin vermez; testler birden çok açar
		FirebaseApp app = FirebaseApp.initializeApp(options.build(), UUID.randomUUID().toString());
		return FirebaseMessaging.getInstance(app);
	}

	private static GoogleCredentials readCredentials(String base64) {
		try {
			byte[] json = Base64.getDecoder().decode(base64.strip());
			return ServiceAccountCredentials.fromStream(new ByteArrayInputStream(json));
		} catch (IOException | IllegalArgumentException exception) {
			// Asıl hata eklenmez: mesajında gizli değerin bir parçası olabilir
			throw new IllegalStateException("FIREBASE_CREDENTIALS_BASE64 okunamadı; değer bozuk veya eksik");
		}
	}

	@Override
	public Set<String> send(List<Push> pushes) {
		Set<String> unregisteredTokens = new HashSet<>();
		if (messaging == null) {
			return unregisteredTokens;
		}
		for (int start = 0; start < pushes.size(); start += MAX_MESSAGES_PER_CALL) {
			int end = Math.min(start + MAX_MESSAGES_PER_CALL, pushes.size());
			unregisteredTokens.addAll(sendPart(pushes.subList(start, end)));
		}
		return unregisteredTokens;
	}

	private Set<String> sendPart(List<Push> pushes) {
		List<Message> messages = new ArrayList<>();
		for (Push push : pushes) {
			messages.add(toMessage(push));
		}

		List<SendResponse> responses;
		try {
			responses = messaging.sendEach(messages).getResponses();
		} catch (FirebaseMessagingException exception) {
			throw new IllegalStateException("Telefon bildirimleri gönderilemedi", exception);
		}

		// Cevaplar, mesajlarla aynı sıradadır
		Set<String> unregisteredTokens = new HashSet<>();
		for (int index = 0; index < responses.size(); index++) {
			SendResponse response = responses.get(index);
			if (response.isSuccessful()) {
				continue;
			}
			MessagingErrorCode errorCode = response.getException().getMessagingErrorCode();
			if (errorCode == MessagingErrorCode.UNREGISTERED) {
				unregisteredTokens.add(pushes.get(index).token());
			} else {
				// FCM'ye hiç ulaşılamadıysa kod boştur; o zaman genel hata kodu işe yarar
				log.warn("Telefon bildirimi gönderilemedi: {} {}", response.getException().getErrorCode(), errorCode);
			}
		}
		return unregisteredTokens;
	}

	private Message toMessage(Push push) {
		return Message.builder()
				.setFid(push.token())
				.setNotification(Notification.builder().setTitle(push.title()).setBody(push.body()).build())
				.putAllData(push.data())
				.setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).build())
				.build();
	}

}
