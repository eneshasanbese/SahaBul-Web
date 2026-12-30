package com.sahabul.integration.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class})
@SpringBootTest
@AutoConfigureMockMvc
class ReviewReplyTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	private Review review;

	/** Yorumu yazan oyuncu. */
	private User reviewer;

	private User otherPlayer;

	@BeforeEach
	void saveReview() {
		jdbc.execute("TRUNCATE users CASCADE");
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		review = testBusinesses.addReview(pitch, 4);
		reviewer = review.getBooking().getPlayer();
		otherPlayer = testUsers.create(UserRole.PLAYER);
	}

	// Cevap

	@Test
	@DisplayName("Oyuncular ve sahip cevap yazar; cevaplar yazılma sırasıyla yorumla birlikte döner (FR-46, FR-47)")
	void repliesInOrder() throws Exception {
		reply(otherPlayer, "Katılıyorum.").andExpect(status().isCreated());
		reply(reviewer, "Sağ ol.").andExpect(status().isCreated());

		reply(business.getOwner(), "Teşekkür ederiz.").andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(review.getId()))
				.andExpect(jsonPath("$.authorName").value(reviewer.getFullName()))
				.andExpect(jsonPath("$.rating").value(4))
				.andExpect(jsonPath("$.comment").value("Zemin çok iyi."))
				.andExpect(jsonPath("$.replies[*].text", contains("Katılıyorum.", "Sağ ol.", "Teşekkür ederiz.")))
				.andExpect(jsonPath("$.replies[*].authorName",
						contains(otherPlayer.getFullName(), reviewer.getFullName(), business.getName())))
				.andExpect(jsonPath("$.replies[*].businessReply", contains(false, false, true)));
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"text\": \"\"}", "{\"text\": \"   \"}"})
	@DisplayName("Cevap boş olamaz (FR-47)")
	void needsText(String body) throws Exception {
		send(otherPlayer, body).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("text"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Cevabını yaz."));

		assertThat(countReplies()).isZero();
	}

	@Test
	@DisplayName("Cevap en çok 500 karakterdir (FR-47)")
	void limitsText() throws Exception {
		reply(otherPlayer, "ğ".repeat(501)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Cevap en çok 500 karakter olabilir."));
		reply(otherPlayer, "ğ".repeat(500)).andExpect(status().isCreated());
	}

	// Yinelenen cevap

	@Test
	@DisplayName("Kişi son cevabının aynısını gönderince ikinci cevap oluşmaz, boşluk fark sayılmaz (FR-47)")
	void ignoresRepeatedReply() throws Exception {
		reply(otherPlayer, "Katılıyorum.").andExpect(status().isCreated());

		reply(otherPlayer, " Katılıyorum. ").andExpect(status().isCreated())
				.andExpect(jsonPath("$.replies", hasSize(1)));

		assertThat(countReplies()).isEqualTo(1);
		assertThat(notificationsOf(reviewer)).containsExactly("REVIEW_REPLIED");
	}

	@Test
	@DisplayName("Aynı metin; araya başka cevap girince, son cevap kaldırılınca ve başkasınca yazılabilir (FR-47)")
	void savesSameTextAgain() throws Exception {
		reply(otherPlayer, "Katılıyorum.");
		reply(reviewer, "Katılıyorum.").andExpect(jsonPath("$.replies", hasSize(2)));

		reply(otherPlayer, "Işıklar da iyi.");
		reply(otherPlayer, "Katılıyorum.").andExpect(jsonPath("$.replies", hasSize(4)));

		jdbc.update("UPDATE review_replies SET removed_at = now() WHERE id = (SELECT max(id) FROM review_replies)");
		reply(otherPlayer, "Katılıyorum.").andExpect(jsonPath("$.replies", hasSize(4)));
		assertThat(countReplies()).isEqualTo(5);
	}

	@Test
	@DisplayName("Kişinin başka yorumdaki aynı cevabı engel olmaz (FR-47)")
	void savesSameTextOnOtherReview() throws Exception {
		Review otherReview = testBusinesses.addReview(pitch, 5);
		testBusinesses.addReply(otherReview, otherPlayer, "Katılıyorum.");

		reply(otherPlayer, "Katılıyorum.").andExpect(status().isCreated())
				.andExpect(jsonPath("$.replies", hasSize(1)));
	}

	@Test
	@DisplayName("Aynı anda gelen 8 aynı cevaptan yalnız biri yazılır (FR-47)")
	void savesOneOfSimultaneousReplies() throws Exception {
		List<String> texts = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			texts.add("Katılıyorum.");
		}

		assertThat(replyAtOnce(texts)).containsOnly(201);

		assertThat(countReplies()).isEqualTo(1);
		assertThat(notificationsOf(reviewer)).hasSize(1);
	}

	@Test
	@DisplayName("Aynı anda gelen farklı metinli 8 cevabın hepsi yazılır (FR-47)")
	void savesAllDifferentReplies() throws Exception {
		List<String> texts = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			texts.add("Cevap " + i);
		}

		assertThat(replyAtOnce(texts)).containsOnly(201);

		assertThat(countReplies()).isEqualTo(8);
	}

	// Bildirim

	@Test
	@DisplayName("Cevap yalnız yorumu yazana bildirilir (FR-58)")
	void notifiesReviewer() throws Exception {
		reply(business.getOwner(), "Teşekkür ederiz.");

		assertThat(jdbc.queryForMap("SELECT user_id, type, target_id, body FROM notifications"))
				.containsEntry("user_id", reviewer.getId())
				.containsEntry("type", "REVIEW_REPLIED")
				.containsEntry("target_id", review.getId())
				.containsEntry("body", "Örnek Halı Saha · A Sahası");
	}

	@Test
	@DisplayName("Kendi yorumuna cevap yazana bildirim gitmez (FR-58)")
	void doesNotNotifyOwnReply() throws Exception {
		reply(reviewer, "Işıklar da iyiydi.").andExpect(status().isCreated());

		assertThat(notificationsOf(reviewer)).isEmpty();
	}

	// Yetki

	@Test
	@DisplayName("Başka sahip, çalışan ve yönetici 403, girişsiz istek 401 alır (FR-10)")
	void rejectsOthers() throws Exception {
		User otherOwner = testBusinesses.create().getOwner();
		User employee = testBusinesses.hire(business);

		for (User user : List.of(otherOwner, employee, testUsers.create(UserRole.ADMIN))) {
			reply(user, "Merhaba.").andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		}
		mvc.perform(post("/api/reviews/" + review.getId() + "/replies").contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\": \"Merhaba.\"}")).andExpect(status().isUnauthorized());

		assertThat(countReplies()).isZero();
	}

	@Test
	@DisplayName("İşletmesi onaylı olmayan sahip cevap yazamaz (FR-12)")
	void rejectsOwnerWithoutApproval() throws Exception {
		User owner = testBusinesses.create(BusinessStatus.PENDING).getOwner();

		reply(owner, "Merhaba.").andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("BUSINESS_NOT_APPROVED"));
	}

	@Test
	@DisplayName("Yayında olmayan sahanın yorumuna oyuncu cevap yazamaz, sahibi yazar (FR-47)")
	void allowsOnlyOwnerOnHiddenPitch() throws Exception {
		jdbc.update("UPDATE pitches SET is_published = false");

		reply(otherPlayer, "Katılıyorum.").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		reply(reviewer, "Sağ ol.").andExpect(status().isNotFound());
		reply(business.getOwner(), "Teşekkür ederiz.").andExpect(status().isCreated());
	}

	// Kaldırılan yorum

	@Test
	@DisplayName("Kaldırılmış ve olmayan yoruma kimse cevap yazamaz (FR-63)")
	void rejectsRemovedReview() throws Exception {
		jdbc.update("UPDATE reviews SET removed_at = now()");

		for (User user : List.of(otherPlayer, reviewer, business.getOwner())) {
			reply(user, "Merhaba.").andExpect(status().isNotFound());
		}
		mvc.perform(post("/api/reviews/0/replies").header("Authorization", testUsers.login(otherPlayer))
				.contentType(MediaType.APPLICATION_JSON).content("{\"text\": \"Merhaba.\"}"))
				.andExpect(status().isNotFound());

		assertThat(countReplies()).isZero();
	}

	@Test
	@DisplayName("Yorum kaldırılırken gelen cevap bekler, sonra 404 alır (FR-63)")
	void waitsForRemoval() throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.queryForMap("SELECT id FROM reviews WHERE id = ? FOR UPDATE", review.getId());
				Future<ResultActions> waitingRequest = executor.submit(() -> reply(otherPlayer, "Katılıyorum."));
				// Yorumun satırı kilitli olduğu sürece cevap sonuçlanmaz
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				jdbc.update("UPDATE reviews SET removed_at = now() WHERE id = ?", review.getId());
				return waitingRequest;
			});

			response.get(10, TimeUnit.SECONDS).andExpect(status().isNotFound());
		}
		assertThat(countReplies()).isZero();
		assertThat(notificationsOf(reviewer)).isEmpty();
	}

	// Yardımcılar

	private ResultActions reply(User user, String text) throws Exception {
		return send(user, "{\"text\": \"" + text + "\"}");
	}

	private ResultActions send(User user, String body) throws Exception {
		return mvc.perform(post("/api/reviews/" + review.getId() + "/replies")
				.header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	/** Aynı oyuncunun cevapları aynı anda gönderilir; HTTP kodları döner. */
	private List<Integer> replyAtOnce(List<String> texts) throws Exception {
		List<Integer> statuses = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(texts.size())) {
			List<Future<ResultActions>> responses = new ArrayList<>();
			for (String text : texts) {
				responses.add(executor.submit(() -> reply(otherPlayer, text)));
			}
			for (Future<ResultActions> response : responses) {
				statuses.add(response.get(30, TimeUnit.SECONDS).andReturn().getResponse().getStatus());
			}
		}
		return statuses;
	}

	private int countReplies() {
		return jdbc.queryForObject("SELECT count(*) FROM review_replies", Integer.class);
	}

	private List<String> notificationsOf(User user) {
		return jdbc.queryForList("SELECT type FROM notifications WHERE user_id = ?", String.class, user.getId());
	}

}
