package com.sahabul.integration.pitch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.Employee;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PitchPhoto;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.EmployeeRepository;
import com.sahabul.repository.PitchPhotoRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestPhotos;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class})
@SpringBootTest
@AutoConfigureMockMvc
class PitchAccessTest {

	/** Hem sahibin hem çalışanın kullandığı, tek bir sahaya ait adresler. */
	private static final List<String> SHARED_ADDRESSES = List.of(
			"GET /api/business/pitches/{id}",
			"PUT /api/business/pitches/{id}",
			"POST /api/business/pitches/{id}/photos",
			"POST /api/business/pitches/{id}/photos/{photoId}/cover",
			"DELETE /api/business/pitches/{id}/photos/{photoId}");

	/** Yalnız sahibin kullandığı, tek bir sahaya ait adresler. */
	private static final List<String> OWNER_ADDRESSES = List.of(
			"PUT /api/business/pitches/{id}/prices",
			"POST /api/business/pitches/{id}/publish",
			"POST /api/business/pitches/{id}/unpublish");

	private static final String LIST = "GET /api/business/pitches";

	private static final String ADD = "POST /api/business/pitches";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private EmployeeRepository employeeRepository;

	@Autowired
	private PitchPhotoRepository pitchPhotoRepository;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	private PitchPhoto photo;

	/** Her test, fotoğraflı bir sahası olan onaylı bir işletmeyle başlar. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		business = testBusinesses.create();
		pitch = testBusinesses.addPitch(business);
		photo = new PitchPhoto();
		photo.setPitch(pitch);
		photo.setSortOrder(1);
		photo.setImage(new byte[] {1});
		photo.setThumbnail(new byte[] {1});
		pitchPhotoRepository.save(photo);
	}

	// Sahip ve çalışan

	@Test
	@DisplayName("Sahip kendi sahasında bütün işlemleri yapar (FR-15, FR-17)")
	void allowsOwner() throws Exception {
		String owner = testUsers.login(business.getOwner());

		send(LIST, owner).andExpect(status().isOk());
		send(ADD, owner).andExpect(status().isCreated());
		for (String address : OWNER_ADDRESSES) {
			assertStatus(address, owner, 200);
		}
		assertSharedAddressesWork(owner);
	}

	@Test
	@DisplayName("Çalışan sahaları görür, bilgileri ve fotoğrafları değiştirir (FR-15)")
	void allowsEmployee() throws Exception {
		String employee = testUsers.login(testBusinesses.hire(business));

		send(LIST, employee).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
		assertSharedAddressesWork(employee);
	}

	@Test
	@DisplayName("Çalışan saha ekleyemez, fiyat giremez, sahayı yayına alamaz ve kaldıramaz (FR-10, FR-15)")
	void rejectsEmployeeOnOwnerAddresses() throws Exception {
		String employee = testUsers.login(testBusinesses.hire(business));

		assertForbidden(ADD, employee, "ACCESS_DENIED");
		for (String address : OWNER_ADDRESSES) {
			assertForbidden(address, employee, "ACCESS_DENIED");
		}
	}

	// Başka işletme

	@Test
	@DisplayName("Başka işletmenin sahibi sahayı göremez ve değiştiremez (FR-10)")
	void rejectsOtherOwner() throws Exception {
		String otherOwner = testUsers.login(testBusinesses.create().getOwner());

		for (String address : SHARED_ADDRESSES) {
			assertForbidden(address, otherOwner, "ACCESS_DENIED");
		}
		for (String address : OWNER_ADDRESSES) {
			assertForbidden(address, otherOwner, "ACCESS_DENIED");
		}
		assertThat(pitchPhotoRepository.existsById(photo.getId())).isTrue();
	}

	@Test
	@DisplayName("Başka işletmenin çalışanı sahayı göremez ve değiştiremez (FR-10)")
	void rejectsOtherEmployee() throws Exception {
		String otherEmployee = testUsers.login(testBusinesses.hire(testBusinesses.create()));

		for (String address : SHARED_ADDRESSES) {
			assertForbidden(address, otherEmployee, "ACCESS_DENIED");
		}
		assertThat(pitchPhotoRepository.existsById(photo.getId())).isTrue();
	}

	@Test
	@DisplayName("Çalışan yalnız şu an çalıştığı işletmenin sahalarını görür (FR-10)")
	void usesCurrentJob() throws Exception {
		User user = testUsers.create(UserRole.EMPLOYEE);
		Employee oldJob = testBusinesses.hire(business, user);
		oldJob.setEndedAt(Instant.now());
		employeeRepository.save(oldJob);
		Business newBusiness = testBusinesses.create();
		testBusinesses.hire(newBusiness, user);
		Pitch newPitch = testBusinesses.addPitch(newBusiness);
		String employee = testUsers.login(user);

		send(LIST, employee).andExpect(jsonPath("$[*].id", contains(newPitch.getId().intValue())));
		assertForbidden("GET /api/business/pitches/{id}", employee, "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Süren işi olmayan çalışan hiçbir sahayı göremez (FR-10)")
	void rejectsEmployeeWithoutJob() throws Exception {
		String employee = testUsers.login(testUsers.create(UserRole.EMPLOYEE));

		assertForbidden(LIST, employee, "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Olmayan saha 404 alır (FR-15)")
	void rejectsUnknownPitch() throws Exception {
		String owner = testUsers.login(business.getOwner());
		jdbc.update("DELETE FROM pitch_photos");
		jdbc.update("DELETE FROM pitches");

		for (String address : SHARED_ADDRESSES) {
			assertStatus(address, owner, 404);
		}
		for (String address : OWNER_ADDRESSES) {
			assertStatus(address, owner, 404);
		}
	}

	// Onaysız işletme ve askı

	@ParameterizedTest
	@EnumSource(value = BusinessStatus.class, names = {"PENDING", "REJECTED"})
	@DisplayName("İşletmesi onaylanmamış sahip saha işlemi yapamaz (FR-11)")
	void rejectsUnapprovedOwner(BusinessStatus businessStatus) throws Exception {
		String owner = testUsers.login(testBusinesses.create(businessStatus).getOwner());

		assertForbiddenEverywhere(owner, "BUSINESS_NOT_APPROVED");
	}

	@Test
	@DisplayName("Hiç başvurmamış sahip saha işlemi yapamaz (FR-11)")
	void rejectsOwnerWithoutBusiness() throws Exception {
		String owner = testUsers.login(testUsers.create(UserRole.OWNER));

		assertForbiddenEverywhere(owner, "BUSINESS_NOT_APPROVED");
	}

	@Test
	@DisplayName("Sahip askıdayken çalışan sahaları göremez ve değiştiremez (FR-70)")
	void rejectsEmployeeOfSuspendedOwner() throws Exception {
		String employee = testUsers.login(testBusinesses.hire(business));
		User owner = business.getOwner();
		owner.setSuspendedAt(Instant.now());
		userRepository.save(owner);

		assertForbidden(LIST, employee, "OWNER_SUSPENDED");
		for (String address : SHARED_ADDRESSES) {
			assertForbidden(address, employee, "OWNER_SUSPENDED");
		}
	}

	// Diğer roller

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = {"PLAYER", "ADMIN"})
	@DisplayName("Oyuncu ve yönetici saha yönetimi adreslerini kullanamaz (FR-10)")
	void rejectsOtherRoles(UserRole role) throws Exception {
		assertForbiddenEverywhere(testUsers.login(testUsers.create(role)), "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Giriş yapmamış kişi saha yönetimi adreslerini kullanamaz (FR-10)")
	void needsLogin() throws Exception {
		String wrongAuthorization = "Bearer yok";

		assertStatus(LIST, wrongAuthorization, 401);
		assertStatus(ADD, wrongAuthorization, 401);
		for (String address : SHARED_ADDRESSES) {
			assertStatus(address, wrongAuthorization, 401);
		}
		for (String address : OWNER_ADDRESSES) {
			assertStatus(address, wrongAuthorization, 401);
		}
	}

	// Yardımcılar

	/** Adres "METOT yol" biçimindedir. Her adrese geçerli bir istek gönderilir; reddin tek nedeni yetki olur. */
	private ResultActions send(String address, String authorization) throws Exception {
		String method = address.split(" ")[0];
		String path = address.split(" ")[1]
				.replace("{id}", pitch.getId().toString())
				.replace("{photoId}", photo.getId().toString());

		if (address.equals("POST /api/business/pitches/{id}/photos")) {
			return mvc.perform(multipart(path)
					.file(new MockMultipartFile("file", "saha.jpg", "image/jpeg", TestPhotos.jpeg(200, 100)))
					.header("Authorization", authorization));
		}
		String body = path.endsWith("/prices")
				? """
				{"weekdayDay": 900, "weekdayEvening": 1500, "weekendDay": 1200, "weekendEvening": 1800,
				 "eveningStartHour": 18}"""
				: """
				{"name": "B Sahası", "description": null, "covered": true, "playersPerSide": 7,
				 "hasShower": true, "hasParking": false}""";
		return mvc.perform(request(HttpMethod.valueOf(method), path)
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private void assertStatus(String address, String authorization, int expected) throws Exception {
		int actual = send(address, authorization).andReturn().getResponse().getStatus();
		assertThat(actual).as(address).isEqualTo(expected);
	}

	private void assertForbidden(String address, String authorization, String code) throws Exception {
		send(address, authorization).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value(code));
	}

	private void assertForbiddenEverywhere(String authorization, String code) throws Exception {
		assertForbidden(LIST, authorization, code);
		assertForbidden(ADD, authorization, code);
		for (String address : SHARED_ADDRESSES) {
			assertForbidden(address, authorization, code);
		}
		for (String address : OWNER_ADDRESSES) {
			assertForbidden(address, authorization, code);
		}
	}

	/** Fotoğraf silme sonda denenir; önceki istekler fotoğrafı bulabilsin. */
	private void assertSharedAddressesWork(String authorization) throws Exception {
		assertStatus("GET /api/business/pitches/{id}", authorization, 200);
		assertStatus("PUT /api/business/pitches/{id}", authorization, 200);
		assertStatus("POST /api/business/pitches/{id}/photos", authorization, 201);
		assertStatus("POST /api/business/pitches/{id}/photos/{photoId}/cover", authorization, 200);
		assertStatus("DELETE /api/business/pitches/{id}/photos/{photoId}", authorization, 200);
	}

}
