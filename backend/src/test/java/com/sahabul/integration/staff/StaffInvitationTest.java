package com.sahabul.integration.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Business;
import com.sahabul.entity.Employee;
import com.sahabul.entity.Invitation;
import com.sahabul.entity.InvitationRecipient;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.InvitationRecipientRepository;
import com.sahabul.repository.InvitationRepository;
import com.sahabul.support.FakeMailService;
import com.sahabul.support.FakeMailService.SentMail;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestInvitations;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestInvitations.class,
		FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class StaffInvitationTest {

	/** Türkiye'de 27 Aralık 2026, 14:31; davetler 3 Ocak 2027, 14:31'e kadar geçerlidir. */
	private static final Instant START = Instant.parse("2026-12-27T11:31:00Z");

	private static final String FIRST = "birinci@example.com";

	private static final String SECOND = "ikinci@example.com";

	private static final String THIRD = "ucuncu@example.com";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakeMailService mail;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private TestInvitations testInvitations;

	@Autowired
	private InvitationRepository invitationRepository;

	@Autowired
	private InvitationRecipientRepository recipientRepository;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private TransactionTemplate transactions;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private User owner;

	@BeforeEach
	void saveBusiness() {
		jdbc.execute("TRUNCATE users CASCADE");
		mail.reset();
		clock.set(START);
		business = testBusinesses.create();
		owner = business.getOwner();
	}

	/** Test yarıda kalırsa bekletilen e-posta gönderimi sonraki teste taşmaz. */
	@AfterEach
	void releaseMails() {
		mail.release();
	}

	// Davet etme

	@Test
	@DisplayName("Davet edilen herkes listede bekliyor görünür; davet 7 gün geçerlidir (FR-13)")
	void createsInvitation() throws Exception {
		invite(1, FIRST, SECOND).andExpect(status().isCreated())
				.andExpect(jsonPath("$.employees", hasSize(0)))
				.andExpect(jsonPath("$.invitations", hasSize(1)))
				.andExpect(jsonPath("$.invitations[0].wantedCount").value(1))
				.andExpect(jsonPath("$.invitations[0].acceptedCount").value(0))
				.andExpect(jsonPath("$.invitations[0].status").value("OPEN"))
				.andExpect(jsonPath("$.invitations[0].recipients[*].fullName", contains("Kişi 1", "Kişi 2")))
				.andExpect(jsonPath("$.invitations[0].recipients[*].email", contains(FIRST, SECOND)))
				.andExpect(jsonPath("$.invitations[0].recipients[*].status", contains("WAITING", "WAITING")));

		Instant expiresAt = invitationRepository.findAll().getFirst().getExpiresAt();
		assertThat(expiresAt).isBetween(START.plus(Duration.ofDays(7)), START.plus(Duration.ofDays(7)).plusSeconds(30));
	}

	@Test
	@DisplayName("Her kişiye kendi kodu, davetin bitişi ve kabul yolu yazan e-posta gider (FR-13)")
	void sendsMails() throws Exception {
		invite(1, FIRST, SECOND).andExpect(status().isCreated());

		SentMail firstMail = mail.lastFor(FIRST);
		assertThat(firstMail.subject()).isEqualTo("SahaBul çalışan davetin");
		assertThat(firstMail.text()).isEqualTo("""
				Merhaba Kişi 1,

				Örnek Halı Saha seni SahaBul'da çalışan olarak davet etti. Davet kodun: %s

				Kod 3 Ocak 2027, 14:31 tarihine kadar geçerlidir. Oyuncu hesabın varsa giriş yap ve Hesabım'da \
				"Çalışan davetini kabul et"e dokun. Yoksa giriş ekranında "Davet kodum var"a dokun.

				Bu daveti beklemiyorsan bu e-postayı dikkate alma.""".formatted(mail.lastCodeFor(FIRST)));
		assertThat(mail.lastCodeFor(SECOND)).isNotEqualTo(mail.lastCodeFor(FIRST));
		assertThat(mail.countFor(FIRST)).isEqualTo(1);
		assertThat(mail.countFor(SECOND)).isEqualTo(1);
	}

	@Test
	@DisplayName("E-posta küçük harfli, ad boşluksuz saklanır; kodun yalnız özeti durur ve cevapta yazmaz (FR-13)")
	void savesPerson() throws Exception {
		String response = post(owner, "/api/business/invitations", """
				{"wantedCount": 1, "people": [{"fullName": "  Örnek Çalışan ", "email": " Birinci@Example.com "}]}""")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

		InvitationRecipient person = recipientRepository.findAll().getFirst();
		assertThat(person.getFullName()).isEqualTo("Örnek Çalışan");
		assertThat(person.getEmail()).isEqualTo(FIRST);
		assertThat(person.getCodeHash()).startsWith("$2a$");
		assertThat(response).doesNotContain(mail.lastCodeFor(FIRST), person.getCodeHash());
	}

	@Test
	@DisplayName("E-postalar birbirini beklemeden aynı anda gönderilir (FR-13)")
	void sendsMailsAtSameTime() throws Exception {
		mail.hold();
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = executor.submit(() -> invite(1, FIRST, SECOND, THIRD));

			// İlk e-posta daha bitmeden üçü de yola çıkmıştır
			await().atMost(Duration.ofSeconds(10)).until(() -> mail.requestedCount() == 3);
			mail.release();

			response.get(10, TimeUnit.SECONDS).andExpect(status().isCreated());
		}
	}

	// Geçersiz davet

	@ParameterizedTest
	@ValueSource(strings = {"null", "0"})
	@DisplayName("Aranan sayı en az 1'dir (FR-13)")
	void needsWantedCount(String wantedCount) throws Exception {
		assertInvalid(post(owner, "/api/business/invitations", """
				{"wantedCount": %s, "people": [{"fullName": "Kişi 1", "email": "%s"}]}""".formatted(wantedCount, FIRST)),
				"wantedCount", "Kaç çalışan aradığını yaz.");
	}

	@Test
	@DisplayName("Kişi sayısını aşan aranan sayı ve yinelenen e-posta tek cevapta bildirilir (FR-13)")
	void rejectsLargeCountAndSameEmail() throws Exception {
		invite(3, FIRST, " BIRINCI@example.com ").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors[*].field", contains("wantedCount", "people[1].email")))
				.andExpect(jsonPath("$.fieldErrors[*].message",
						contains("Aradığın sayı, davet ettiğin kişi sayısından fazla olamaz.",
								"Bu e-posta listede iki kez var.")));

		assertNothingIsSaved();
	}

	@Test
	@DisplayName("Kişinin boş adı ve bozuk e-postası kendi satırında bildirilir (FR-13)")
	void rejectsInvalidPerson() throws Exception {
		assertInvalid(post(owner, "/api/business/invitations", """
				{"wantedCount": 1, "people": [{"fullName": "Kişi 1", "email": "%s"}, {"fullName": " ", "email": "%s"}]}"""
				.formatted(FIRST, SECOND)), "people[1].fullName", "Adını yaz.");
		assertInvalid(invite(1, FIRST, "bozuk"), "people[1].email", "Geçerli bir e-posta yaz.");
	}

	@Test
	@DisplayName("En az 1, en çok 10 kişi davet edilir (FR-13)")
	void limitsPeople() throws Exception {
		assertInvalid(invite(1), "people", "En az bir kişi ekle.");
		assertInvalid(invite(1, emails(11)), "people", "En çok 10 kişi davet edilir.");

		invite(10, emails(10)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.invitations[0].recipients", hasSize(10)));
	}

	@Test
	@DisplayName("İşletmenin süren çalışanı davet edilemez, ayrılmış çalışanı edilir (FR-13, FR-14)")
	void rejectsCurrentEmployee() throws Exception {
		User employee = testBusinesses.hire(business);

		invite(1, FIRST, employee.getEmail()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ALREADY_EMPLOYEE"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("people[1].email"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Bu kişi zaten çalışanın."));
		assertThat(mail.requestedCount()).isZero();

		jdbc.update("UPDATE employees SET ended_at = now()");
		invite(1, FIRST, employee.getEmail()).andExpect(status().isCreated());
	}

	@Test
	@DisplayName("Başka işletmede çalışan kişi ve sahip davet edilebilir; nedeni davet edene söylenmez (FR-13)")
	void invitesPeopleOfOtherBusinesses() throws Exception {
		Business otherBusiness = testBusinesses.create();
		User otherEmployee = testBusinesses.hire(otherBusiness);

		invite(1, otherEmployee.getEmail(), otherBusiness.getOwner().getEmail()).andExpect(status().isCreated())
				.andExpect(jsonPath("$.invitations[0].recipients[*].status", contains("WAITING", "WAITING")));
	}

	// Gönderilemeyen kod

	@Test
	@DisplayName("Kodu gitmeyen kişi ayrı işaretlenir, diğerlerinin kodu çalışır (FR-13)")
	void marksPersonWithoutCode() throws Exception {
		mail.failFor(SECOND);

		invite(1, FIRST, SECOND, THIRD).andExpect(status().isCreated())
				.andExpect(jsonPath("$.invitations[0].recipients[*].status",
						contains("WAITING", "NOT_SENT", "WAITING")));

		verify(FIRST, mail.lastCodeFor(FIRST)).andExpect(status().isOk());
		verify(THIRD, mail.lastCodeFor(THIRD)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Kodu gitmeyen kişiye yeni kod gönderilir veya daveti iptal edilir (FR-13)")
	void repairsPersonWithoutCode() throws Exception {
		mail.failFor(SECOND);
		mail.failFor(THIRD);
		invite(1, FIRST, SECOND, THIRD);
		mail.reset();

		resend(personOf(SECOND)).andExpect(status().isOk())
				.andExpect(jsonPath("$.invitations[0].recipients[1].status").value("WAITING"));
		cancel(personOf(THIRD)).andExpect(status().isOk())
				.andExpect(jsonPath("$.invitations[0].recipients[2].status").value("CANCELLED"));

		verify(SECOND, mail.lastCodeFor(SECOND)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("\"Gitmedi\" sayılan e-posta sonradan ulaşırsa kodu çalışır (FR-13)")
	void acceptsLateMail() throws Exception {
		mail.failFor(SECOND);
		invite(1, FIRST, SECOND);

		verify(SECOND, mail.lastRequestedCodeFor(SECOND)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Hiçbir kod gönderilemezse davet kaydedilmez (FR-13)")
	void deletesInvitationWithoutMails() throws Exception {
		mail.setFailing(true);

		invite(1, FIRST, SECOND).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("INVITATION_NOT_SENT"))
				.andExpect(jsonPath("$.detail").value("Davet gönderilemedi."));

		assertNothingIsSaved();
		assertInvalidCode(verify(FIRST, mail.lastRequestedCodeFor(FIRST)));
	}

	@Test
	@DisplayName("Kodlar \"gitmedi\" sayılırken biri daveti kabul ettiyse davet kalır (FR-13)")
	void keepsInvitationAcceptedMeanwhile() throws Exception {
		mail.setFailing(true);
		mail.hold();
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = executor.submit(() -> invite(2, FIRST, SECOND));
			await().atMost(Duration.ofSeconds(10)).until(() -> mail.requestedCount() == 2);

			// E-posta sunucusu daha cevap vermeden birinci kişi kodunu kullanır
			accept(FIRST, mail.lastRequestedCodeFor(FIRST)).andExpect(status().isOk());
			mail.release();

			response.get(10, TimeUnit.SECONDS).andExpect(status().isCreated())
					.andExpect(jsonPath("$.employees", hasSize(1)))
					.andExpect(jsonPath("$.invitations[0].recipients[*].status", contains("ACCEPTED", "NOT_SENT")));
		}
	}

	@Test
	@DisplayName("Kodun gittiği, davet başka işlemde kilitliyken yazılmaz; o işlemin ardından yazılır (FR-13)")
	void waitsForLockBeforeMarking() throws Exception {
		mail.hold();
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = executor.submit(() -> invite(1, FIRST));
			await().atMost(Duration.ofSeconds(10)).until(() -> mail.requestedCount() == 1);

			// Yanlış kod denemesi gibi: daveti kilitler, kişiyi okur, bütün alanlarıyla geri yazar
			transactions.executeWithoutResult(transaction -> {
				Long invitationId = invitationRepository.findAll().getFirst().getId();
				invitationRepository.lockById(invitationId);
				InvitationRecipient person = recipientRepository.findAll().getFirst();
				mail.release();
				assertThrows(TimeoutException.class, () -> response.get(1, TimeUnit.SECONDS));
				person.setAttemptCount(1);
			});

			response.get(10, TimeUnit.SECONDS).andExpect(status().isCreated())
					.andExpect(jsonPath("$.invitations[0].recipients[0].status").value("WAITING"));
		}
		assertThat(personOf(FIRST).getAttemptCount()).isEqualTo(1);
	}

	// Yeni kod

	@Test
	@DisplayName("Yeni kod gönderilince eski kod geçersiz olur, davetin bitişi değişmez (FR-13)")
	void replacesCode() throws Exception {
		invite(1, FIRST);
		String oldCode = mail.lastCodeFor(FIRST);
		Instant expiresAt = invitationRepository.findAll().getFirst().getExpiresAt();
		clock.advance(Duration.ofDays(2));

		resend(personOf(FIRST)).andExpect(status().isOk());

		String newCode = mail.lastCodeFor(FIRST);
		assertThat(newCode).isNotEqualTo(oldCode);
		assertThat(mail.lastFor(FIRST).text()).contains("3 Ocak 2027, 14:31");
		assertThat(invitationRepository.findAll().getFirst().getExpiresAt()).isEqualTo(expiresAt);
		verify(FIRST, newCode).andExpect(status().isOk());
		assertInvalidCode(verify(FIRST, oldCode));
	}

	@Test
	@DisplayName("Yeni kod gönderilemezse kişi \"kod gitmedi\" olur, eski kodu da çalışmaz (FR-13)")
	void marksPersonWhenResendFails() throws Exception {
		invite(1, FIRST);
		String oldCode = mail.lastCodeFor(FIRST);
		mail.setFailing(true);

		resend(personOf(FIRST)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("EMAIL_NOT_SENT"));

		staff().andExpect(jsonPath("$.invitations[0].recipients[0].status").value("NOT_SENT"));
		assertInvalidCode(verify(FIRST, oldCode));
	}

	@Test
	@DisplayName("5 yanlış denemeden sonra doğru kod da reddedilir; yalnız o kişi kilitlenir (FR-13)")
	void locksCode() throws Exception {
		invite(1, FIRST, SECOND);

		enterWrongCode(FIRST, 4);
		verify(FIRST, mail.lastCodeFor(FIRST)).andExpect(status().isOk());
		enterWrongCode(FIRST, 1);

		assertInvalidCode(verify(FIRST, mail.lastCodeFor(FIRST)));
		staff().andExpect(jsonPath("$.invitations[0].recipients[*].status", contains("LOCKED", "WAITING")));
		verify(SECOND, mail.lastCodeFor(SECOND)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Kilitlenen kişiye yeni kod gönderilince deneme sayısı sıfırlanır (FR-13)")
	void resendUnlocksPerson() throws Exception {
		invite(1, FIRST);
		enterWrongCode(FIRST, 5);

		resend(personOf(FIRST)).andExpect(status().isOk())
				.andExpect(jsonPath("$.invitations[0].recipients[0].status").value("WAITING"));

		assertThat(personOf(FIRST).getAttemptCount()).isZero();
		verify(FIRST, mail.lastCodeFor(FIRST)).andExpect(status().isOk());
	}

	// İptal

	@Test
	@DisplayName("İptal edilen kişinin kodu çalışmaz; aranan sayı ve diğer kişi değişmez (FR-13)")
	void cancelsPerson() throws Exception {
		invite(2, FIRST, SECOND);

		cancel(personOf(FIRST)).andExpect(status().isOk())
				.andExpect(jsonPath("$.invitations[0].wantedCount").value(2))
				.andExpect(jsonPath("$.invitations[0].recipients[*].status", contains("CANCELLED", "WAITING")));

		assertInvalidCode(verify(FIRST, mail.lastCodeFor(FIRST)));
		verify(SECOND, mail.lastCodeFor(SECOND)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("İkinci iptal 200 alır ve iptal zamanını değiştirmez; iptal edilene yeni kod gönderilemez (FR-13)")
	void repeatsCancelSafely() throws Exception {
		InvitationRecipient person = testInvitations.invite(business, FIRST, "111111");
		cancel(person).andExpect(status().isOk());
		Instant cancelledAt = personOf(FIRST).getCancelledAt();
		clock.advance(Duration.ofHours(1));

		cancel(person).andExpect(status().isOk());

		assertThat(personOf(FIRST).getCancelledAt()).isEqualTo(cancelledAt);
		assertChanged(resend(person));
	}

	@Test
	@DisplayName("Kabul etmiş kişinin daveti iptal edilemez, ona yeni kod gönderilemez (FR-13)")
	void protectsAcceptedPerson() throws Exception {
		InvitationRecipient person = testInvitations.invite(business, FIRST, "111111");
		accept(FIRST, "111111").andExpect(status().isOk());

		assertChanged(cancel(person));
		assertChanged(resend(person));

		assertThat(mail.requestedCount()).isZero();
	}

	// Süre ve durumlar

	@Test
	@DisplayName("Kod 7 gün dolmadan 1 dakika önce geçerli, 1 dakika sonra geçersizdir (FR-13)")
	void expires() throws Exception {
		invite(1, FIRST);
		String code = mail.lastCodeFor(FIRST);

		clock.set(START.plus(Duration.ofDays(7)).minusSeconds(60));
		verify(FIRST, code).andExpect(status().isOk());
		clock.set(START.plus(Duration.ofDays(7)).plusSeconds(60));
		assertInvalidCode(verify(FIRST, code));
	}

	@Test
	@DisplayName("Süresi dolan davette kabul eden ve iptal edilen kişinin durumu değişmez, bekleyene yeni kod gitmez (FR-13)")
	void showsExpiredInvitation() throws Exception {
		Invitation invitation = testInvitations.add(business, 2);
		testInvitations.addPerson(invitation, FIRST, "111111");
		InvitationRecipient cancelled = testInvitations.addPerson(invitation, SECOND, "222222");
		InvitationRecipient waiting = testInvitations.addPerson(invitation, THIRD, "333333");
		accept(FIRST, "111111").andExpect(status().isOk());
		cancel(cancelled).andExpect(status().isOk());

		clock.advance(Duration.ofDays(8));

		staff().andExpect(jsonPath("$.invitations[0].status").value("EXPIRED"))
				.andExpect(jsonPath("$.invitations[0].acceptedCount").value(1))
				.andExpect(jsonPath("$.invitations[0].recipients[*].status",
						contains("ACCEPTED", "CANCELLED", "EXPIRED")));
		assertChanged(resend(waiting));
	}

	@Test
	@DisplayName("Dolan davet süresi geçse de dolu görünür; bekleyen kişi geçersiz olur ve yeni kod alamaz (FR-66)")
	void showsFullInvitation() throws Exception {
		Invitation invitation = testInvitations.add(business, 1);
		testInvitations.addPerson(invitation, FIRST, "111111");
		InvitationRecipient waiting = testInvitations.addPerson(invitation, SECOND, "222222");
		accept(FIRST, "111111").andExpect(status().isOk());

		staff().andExpect(jsonPath("$.invitations[0].status").value("FULL"))
				.andExpect(jsonPath("$.invitations[0].recipients[*].status", contains("ACCEPTED", "FULL")));
		assertChanged(resend(waiting));

		clock.advance(Duration.ofDays(8));
		staff().andExpect(jsonPath("$.invitations[0].status").value("FULL"));
	}

	// Liste ve yetki

	@Test
	@DisplayName("Çalışanlar işe giriş sırasıyla, davetler yeniden eskiye gelir; ayrılan çalışan görünmez (FR-14)")
	void listsStaff() throws Exception {
		Employee first = testBusinesses.hire(business, testUsers.create(UserRole.EMPLOYEE));
		Employee ended = testBusinesses.hire(business, testUsers.create(UserRole.EMPLOYEE));
		Employee last = testBusinesses.hire(business, testUsers.create(UserRole.EMPLOYEE));
		jdbc.update("UPDATE employees SET ended_at = now() WHERE id = ?", ended.getId());
		jdbc.update("UPDATE employees SET created_at = '2026-09-10T08:00:00Z' WHERE id = ?", first.getId());
		Invitation newest = testInvitations.add(business, 1);
		testBusinesses.hire(testBusinesses.create());

		staff().andExpect(status().isOk())
				.andExpect(jsonPath("$.employees[*].id", contains(first.getId().intValue(), last.getId().intValue())))
				.andExpect(jsonPath("$.employees[0].fullName").value(first.getUser().getFullName()))
				.andExpect(jsonPath("$.employees[0].email").value(first.getUser().getEmail()))
				.andExpect(jsonPath("$.employees[0].startedAt").value("2026-09-10T08:00:00Z"))
				.andExpect(jsonPath("$.invitations", hasSize(4)))
				.andExpect(jsonPath("$.invitations[0].id").value(newest.getId()))
				.andExpect(jsonPath("$.invitations[0].recipients", hasSize(0)));
	}

	@Test
	@DisplayName("Kadroyu yalnız sahip görür ve değiştirir; diğer roller 403, girişsiz istek 401 alır (FR-10)")
	void allowsOnlyOwner() throws Exception {
		InvitationRecipient person = testInvitations.invite(business, FIRST, "111111");
		List<User> others = List.of(testBusinesses.hire(business), testUsers.create(UserRole.PLAYER),
				testUsers.create(UserRole.ADMIN));

		for (User other : others) {
			staff(other).andExpect(status().isForbidden());
			invite(other, 1, SECOND).andExpect(status().isForbidden());
			cancel(other, person).andExpect(status().isForbidden());
			post(other, "/api/business/invitation-recipients/" + person.getId() + "/resend", "")
					.andExpect(status().isForbidden());
			post(other, "/api/business/employees/1/remove", "").andExpect(status().isForbidden());
		}
		mvc.perform(MockMvcRequestBuilders.get("/api/business/staff")).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("İşletmesi onaylanmamış sahip çalışan davet edemez (FR-12)")
	void needsApprovedBusiness() throws Exception {
		User newOwner = testBusinesses.create(BusinessStatus.PENDING).getOwner();

		invite(newOwner, 1, FIRST).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("BUSINESS_NOT_APPROVED"));
		staff(newOwner).andExpect(status().isForbidden());

		assertNothingIsSaved();
	}

	@Test
	@DisplayName("Sahip başka işletmenin davetine ve çalışanına dokunamaz, 404 alır (FR-10)")
	void protectsOtherBusinesses() throws Exception {
		Business otherBusiness = testBusinesses.create();
		InvitationRecipient person = testInvitations.invite(otherBusiness, FIRST, "111111");
		Employee employee = testBusinesses.hire(otherBusiness, testUsers.create(UserRole.EMPLOYEE));

		cancel(person).andExpect(status().isNotFound());
		resend(person).andExpect(status().isNotFound());
		post(owner, "/api/business/employees/" + employee.getId() + "/remove", "").andExpect(status().isNotFound());
		post(owner, "/api/business/employees/0/remove", "").andExpect(status().isNotFound());

		assertThat(personOf(FIRST).getCancelledAt()).isNull();
		verify(FIRST, "111111").andExpect(status().isOk());
	}

	@Test
	@DisplayName("Davet sayısı artınca listenin sorgu sayısı artmaz")
	void usesSameQueryCount() throws Exception {
		String login = testUsers.login(owner);
		testBusinesses.hire(business);
		// İlk istek oturumun son kullanım zamanını da yazabilir; sayıma girmez
		countQueries(login);

		long queriesForOne = countQueries(login);
		for (int i = 0; i < 4; i++) {
			testBusinesses.hire(business);
		}

		assertThat(countQueries(login)).isEqualTo(queriesForOne);
	}

	// Yardımcılar

	private ResultActions invite(int wantedCount, String... emails) throws Exception {
		return invite(owner, wantedCount, emails);
	}

	/** "Kişi 1", "Kişi 2" ... adlı kişileri davet eder. */
	private ResultActions invite(User user, int wantedCount, String... emails) throws Exception {
		StringBuilder people = new StringBuilder();
		for (int i = 0; i < emails.length; i++) {
			people.append(i == 0 ? "" : ",")
					.append("{\"fullName\": \"Kişi %d\", \"email\": \"%s\"}".formatted(i + 1, emails[i]));
		}
		return post(user, "/api/business/invitations",
				"{\"wantedCount\": %d, \"people\": [%s]}".formatted(wantedCount, people));
	}

	private String[] emails(int count) {
		String[] emails = new String[count];
		for (int i = 0; i < count; i++) {
			emails[i] = "davetli" + i + "@example.com";
		}
		return emails;
	}

	private ResultActions resend(InvitationRecipient person) throws Exception {
		return post(owner, "/api/business/invitation-recipients/" + person.getId() + "/resend", "");
	}

	private ResultActions cancel(InvitationRecipient person) throws Exception {
		return cancel(owner, person);
	}

	private ResultActions cancel(User user, InvitationRecipient person) throws Exception {
		return post(user, "/api/business/invitation-recipients/" + person.getId() + "/cancel", "");
	}

	private ResultActions staff() throws Exception {
		return staff(owner);
	}

	private ResultActions staff(User user) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.get("/api/business/staff")
				.header("Authorization", testUsers.login(user)));
	}

	private ResultActions post(User user, String address, String body) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post(address).header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	/** Girişsiz kişi kodunu denetler. */
	private ResultActions verify(String email, String code) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post("/api/invitations/verify")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"code\": \"%s\"}".formatted(email, code)));
	}

	private ResultActions accept(String email, String code) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post("/api/invitations/accept")
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"email": "%s", "code": "%s", "phone": "+905550000001", "password": "parola12"}"""
						.formatted(email, code)));
	}

	private void enterWrongCode(String email, int times) throws Exception {
		// Doğru koddan farklı bir kod
		String wrongCode = mail.lastCodeFor(email).equals("000000") ? "000001" : "000000";
		for (int i = 0; i < times; i++) {
			assertInvalidCode(verify(email, wrongCode));
		}
	}

	private InvitationRecipient personOf(String email) {
		Long id = jdbc.queryForObject("SELECT id FROM invitation_recipients WHERE email = ?", Long.class, email);
		return recipientRepository.findById(id).orElseThrow();
	}

	private void assertInvalid(ResultActions response, String field, String message) throws Exception {
		response.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value(field))
				.andExpect(jsonPath("$.fieldErrors[0].message").value(message));
		assertNothingIsSaved();
		assertThat(mail.requestedCount()).isZero();
	}

	private void assertInvalidCode(ResultActions response) throws Exception {
		response.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_CODE"));
	}

	private void assertChanged(ResultActions response) throws Exception {
		response.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVITATION_CHANGED"));
	}

	private void assertNothingIsSaved() {
		assertThat(invitationRepository.count()).isZero();
		assertThat(recipientRepository.count()).isZero();
	}

	private long countQueries(String login) throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();
		mvc.perform(MockMvcRequestBuilders.get("/api/business/staff").header("Authorization", login))
				.andExpect(status().isOk());
		return statistics.getPrepareStatementCount();
	}

}
