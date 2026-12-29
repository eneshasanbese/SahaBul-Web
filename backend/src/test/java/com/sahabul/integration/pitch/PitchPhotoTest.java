package com.sahabul.integration.pitch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PitchPhoto;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestPhotos;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.RestTestClient.ResponseSpec;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** Dosya boyutu sınırını gerçek sunucu uygular; bu yüzden sunucu da rastgele bir portta açılır. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class})
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class PitchPhotoTest {

	@Autowired
	private MockMvc mvc;

	@LocalServerPort
	private int port;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transactions;

	private Business business;

	private Pitch pitch;

	private String authorization;

	/** Her test, fotoğrafı olmayan tek bir sahayla başlar. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		business = testBusinesses.create();
		pitch = testBusinesses.addPitch(business);
		authorization = testUsers.login(business.getOwner());
	}

	// Ekleme

	@Test
	@DisplayName("Fotoğraflar ekleniş sırasıyla durur, ilk fotoğraf kapaktır (FR-15)")
	void addsPhotos() throws Exception {
		ResultActions firstResponse = add(TestPhotos.jpeg(200, 100));
		Long first = savedPhotos().getFirst();
		assertPhotos(firstResponse.andExpect(status().isCreated()), List.of(first));

		ResultActions secondResponse = add(TestPhotos.jpeg(200, 100));
		Long second = savedPhotos().getLast();
		assertPhotos(secondResponse.andExpect(status().isCreated()), List.of(first, second));

		assertPitchShows(List.of(first, second), first);
	}

	@Test
	@DisplayName("Altıncı fotoğraf eklenemez (FR-15)")
	void rejectsSixthPhoto() throws Exception {
		List<Long> photos = addFivePhotos();

		add(TestPhotos.jpeg(200, 100)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PHOTO_LIMIT_REACHED"))
				.andExpect(jsonPath("$.detail").value("Bir sahaya en çok 5 fotoğraf eklenir."));

		assertThat(savedPhotos()).isEqualTo(photos);
	}

	@Test
	@DisplayName("Aynı anda gönderilen 8 fotoğraftan yalnız 5'i eklenir (FR-15)")
	void addsOnlyFiveOfSimultaneousPhotos() throws Exception {
		byte[] file = TestPhotos.jpeg(200, 100);
		Callable<Integer> request = () -> add(file).andReturn().getResponse().getStatus();

		List<Integer> statuses = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			for (Future<Integer> result : executor.invokeAll(Collections.nCopies(8, request))) {
				statuses.add(result.get());
			}
		}

		assertThat(statuses).containsExactlyInAnyOrder(201, 201, 201, 201, 201, 422, 422, 422);
		assertSortOrders(1, 2, 3, 4, 5);
	}

	@Test
	@DisplayName("Fotoğraf olarak açılamayan dosya eklenmez (FR-15)")
	void rejectsInvalidPhoto() throws Exception {
		assertInvalidPhoto(add(TestPhotos.png(200, 100)));

		assertThat(savedPhotos()).isEmpty();
	}

	@Test
	@DisplayName("Fotoğraf işlenirken saha kilitlenmez (FR-15)")
	void encodesBeforeLock() throws Exception {
		byte[] notPhoto = {1, 2, 3};

		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			ResultActions response = transactions.execute(transaction -> {
				jdbc.queryForList("SELECT id FROM pitches WHERE id = ? FOR UPDATE", pitch.getId());
				// Saha başka bir işlemde kilitliyken bile dosyanın bozuk olduğu hemen anlaşılır
				Future<ResultActions> request = executor.submit(() -> add(notPhoto));
				try {
					return request.get(10, TimeUnit.SECONDS);
				} catch (Exception exception) {
					throw new AssertionError("İstek saha kilidini bekledi", exception);
				}
			});
			assertInvalidPhoto(response);
		}
	}

	@Test
	@DisplayName("Dosya gönderilmezse istek okunamaz (FR-15)")
	void needsFile() throws Exception {
		mvc.perform(multipart(photosAddress()).header("Authorization", authorization))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("Fotoğraf formu yerine başka bir istek gelirse istek okunamaz (FR-15)")
	void needsForm() throws Exception {
		mvc.perform(post(photosAddress()).header("Authorization", authorization)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	// Kapak

	@Test
	@DisplayName("Kapak yapılan fotoğraf başa geçer, diğerlerinin sırası korunur (FR-15)")
	void movesCoverToFront() throws Exception {
		List<Long> photos = addFivePhotos();
		Long fourth = photos.get(3);
		List<Long> expected = List.of(fourth, photos.get(0), photos.get(1), photos.get(2), photos.get(4));

		assertPhotos(makeCover(pitch, fourth).andExpect(status().isOk()), expected);

		assertPitchShows(expected, fourth);
		assertSortOrders(1, 2, 3, 4, 5);
	}

	@Test
	@DisplayName("Kapak olan fotoğrafı yeniden kapak yapmak sırayı değiştirmez (FR-15)")
	void repeatsCover() throws Exception {
		List<Long> photos = addFivePhotos();

		assertPhotos(makeCover(pitch, photos.getFirst()).andExpect(status().isOk()), photos);
	}

	// Silme

	@Test
	@DisplayName("Aradaki fotoğraf silinince diğerlerinin sırasında boşluk kalmaz (FR-15)")
	void closesGap() throws Exception {
		List<Long> photos = addFivePhotos();
		List<Long> expected = List.of(photos.get(0), photos.get(2), photos.get(3), photos.get(4));

		assertPhotos(remove(pitch, photos.get(1)).andExpect(status().isOk()), expected);

		assertPitchShows(expected, photos.getFirst());
		assertSortOrders(1, 2, 3, 4);
	}

	@Test
	@DisplayName("Aynı anda silinen iki fotoğraf sırada boşluk bırakmaz (FR-15)")
	void closesGapOfSimultaneousRemovals() throws Exception {
		List<Long> photos = addFivePhotos();

		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			// İlk silme: transaction bitene kadar saha kilitli kalır
			Future<ResultActions> second = transactions.execute(transaction -> {
				jdbc.queryForList("SELECT id FROM pitches WHERE id = ? FOR UPDATE", pitch.getId());
				jdbc.update("DELETE FROM pitch_photos WHERE id = ?", photos.getFirst());
				jdbc.update("UPDATE pitch_photos SET sort_order = sort_order - 1 WHERE pitch_id = ?", pitch.getId());
				Future<ResultActions> waitingRequest = executor.submit(() -> remove(pitch, photos.get(2)));
				// Kilit yüzünden ikinci silme 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});
			second.get(10, TimeUnit.SECONDS).andExpect(status().isOk());
		}

		assertThat(savedPhotos()).containsExactly(photos.get(1), photos.get(3), photos.get(4));
		assertSortOrders(1, 2, 3);
	}

	@Test
	@DisplayName("Kapak silinince sıradaki fotoğraf kapak olur (FR-15)")
	void replacesRemovedCover() throws Exception {
		List<Long> photos = addFivePhotos();

		remove(pitch, photos.getFirst()).andExpect(status().isOk());

		assertPitchShows(photos.subList(1, 5), photos.get(1));
	}

	@Test
	@DisplayName("Son fotoğraf da silinebilir; saha fotoğrafsız kalır (FR-15)")
	void removesLastPhoto() throws Exception {
		add(TestPhotos.jpeg(200, 100));

		remove(pitch, savedPhotos().getFirst()).andExpect(status().isOk()).andExpect(content().json("[]"));

		assertPitchShows(List.of(), null);
	}

	@Test
	@DisplayName("Başka sahanın fotoğrafı bu sahadan silinemez ve kapak yapılamaz (FR-15)")
	void rejectsPhotoOfOtherPitch() throws Exception {
		List<Long> photos = addFivePhotos();
		Pitch otherPitch = testBusinesses.addPitch(business);

		assertNotFound(remove(otherPitch, photos.get(1)));
		assertNotFound(makeCover(otherPitch, photos.get(1)));

		assertThat(savedPhotos()).isEqualTo(photos);
	}

	// Gösterme

	@Test
	@DisplayName("Fotoğraf ve küçük kopyası giriş yapmadan açılır ve telefonda saklanır (FR-15)")
	void showsPhotoWithoutLogin() throws Exception {
		add(TestPhotos.jpeg(1280, 960));
		Long photo = savedPhotos().getFirst();

		assertPhoto(mvc.perform(get("/api/photos/" + photo)), 1280, 960);
		assertPhoto(mvc.perform(get("/api/photos/" + photo + "/thumbnail")), 400, 300);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/photos/1", "/api/photos/1/thumbnail"})
	@DisplayName("Olmayan fotoğraf 404 alır (FR-15)")
	void rejectsUnknownPhoto(String address) throws Exception {
		// Fotoğraflar her testten önce silinir ve numaraları yeniden kullanılmaz
		assertNotFound(mvc.perform(get(address)));
	}

	@Test
	@DisplayName("Saha listesi ve ayrıntısı fotoğrafların dosyalarını okumaz (FR-15)")
	void doesNotReadFilesForPitch() throws Exception {
		List<Long> photos = addFivePhotos();
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();

		assertPitchShows(photos, photos.getFirst());

		assertThat(statistics.getEntityStatistics(PitchPhoto.class.getName()).getLoadCount()).isZero();
	}

	// Dosya boyutu, gerçek sunucuda

	@Test
	@DisplayName("900 KB'lık fotoğraf kabul edilir (FR-15)")
	void acceptsFileUnderLimit() throws Exception {
		sendToServer(photoOfSize(900 * 1024)).expectStatus().isCreated();

		assertThat(savedPhotos()).hasSize(1);
	}

	@Test
	@DisplayName("1 MB'ı geçen fotoğraf reddedilir (FR-15)")
	void rejectsFileOverLimit() throws Exception {
		sendToServer(photoOfSize(1100 * 1024)).expectStatus().isEqualTo(413)
				.expectBody().jsonPath("$.code").isEqualTo("FILE_TOO_LARGE");

		assertThat(savedPhotos()).isEmpty();
	}

	// Yardımcılar: istekler

	private String photosAddress() {
		return "/api/business/pitches/" + pitch.getId() + "/photos";
	}

	private ResultActions add(byte[] file) throws Exception {
		return mvc.perform(multipart(photosAddress())
				.file(new MockMultipartFile("file", "saha.jpg", "image/jpeg", file))
				.header("Authorization", authorization));
	}

	private List<Long> addFivePhotos() throws Exception {
		for (int i = 0; i < 5; i++) {
			add(TestPhotos.jpeg(200, 100)).andExpect(status().isCreated());
		}
		return savedPhotos();
	}

	private ResultActions remove(Pitch photoPitch, Long photoId) throws Exception {
		return mvc.perform(delete("/api/business/pitches/" + photoPitch.getId() + "/photos/" + photoId)
				.header("Authorization", authorization));
	}

	private ResultActions makeCover(Pitch photoPitch, Long photoId) throws Exception {
		return mvc.perform(post("/api/business/pitches/" + photoPitch.getId() + "/photos/" + photoId + "/cover")
				.header("Authorization", authorization));
	}

	/** Dosyayı, uygulamanın yaptığı gibi ağ üzerinden gerçek sunucuya gönderir. */
	private ResponseSpec sendToServer(byte[] file) {
		MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
		form.add("file", new ByteArrayResource(file) {
			@Override
			public String getFilename() {
				return "saha.jpg";
			}
		});
		return RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build()
				.post().uri(photosAddress())
				.header("Authorization", authorization)
				.contentType(MediaType.MULTIPART_FORM_DATA)
				.body(form)
				.exchange();
	}

	/** Fotoğrafın sonunu, resmi bozmayan boş baytlarla istenen boyuta tamamlar. */
	private byte[] photoOfSize(int size) throws Exception {
		return Arrays.copyOf(TestPhotos.jpeg(1280, 960), size);
	}

	// Yardımcılar: kayıtlar ve kontroller

	private List<Long> savedPhotos() {
		return jdbc.queryForList("SELECT id FROM pitch_photos WHERE pitch_id = ? ORDER BY sort_order", Long.class,
				pitch.getId());
	}

	private void assertSortOrders(Integer... expected) {
		assertThat(jdbc.queryForList("SELECT sort_order FROM pitch_photos WHERE pitch_id = ? ORDER BY sort_order",
				Integer.class, pitch.getId())).containsExactly(expected);
	}

	/** Cevap, fotoğraf kimliklerinin yeni sırasıdır. */
	private void assertPhotos(ResultActions response, List<Long> expected) throws Exception {
		// STRICT: sıra farklıysa test başarısız olur
		response.andExpect(content().json(expected.toString(), JsonCompareMode.STRICT));
		assertThat(savedPhotos()).isEqualTo(expected);
	}

	/** Saha ayrıntısı fotoğrafları bu sırayla, saha listesi bu kapağı verir. */
	private void assertPitchShows(List<Long> photos, Long cover) throws Exception {
		String pitches = "/api/business/pitches";

		String detail = mvc.perform(get(pitches + "/" + pitch.getId()).header("Authorization", authorization))
				.andReturn().getResponse().getContentAsString();
		String list = mvc.perform(get(pitches).header("Authorization", authorization))
				.andReturn().getResponse().getContentAsString();

		assertThat(JsonPath.<List<Number>>read(detail, "$.photoIds")).extracting(Number::longValue).isEqualTo(photos);
		Number coverPhotoId = JsonPath.read(list, "$[0].coverPhotoId");
		assertThat(coverPhotoId == null ? null : coverPhotoId.longValue()).isEqualTo(cover);
	}

	private void assertPhoto(ResultActions response, int width, int height) throws Exception {
		response.andExpect(status().isOk());
		response.andExpect(content().contentType(MediaType.IMAGE_JPEG));
		response.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=31536000, public, immutable"));
		BufferedImage image = TestPhotos.open(response.andReturn().getResponse().getContentAsByteArray());
		assertThat(image.getWidth()).isEqualTo(width);
		assertThat(image.getHeight()).isEqualTo(height);
	}

	private void assertInvalidPhoto(ResultActions response) throws Exception {
		response.andExpect(status().isUnprocessableContent());
		response.andExpect(jsonPath("$.code").value("INVALID_PHOTO"));
		response.andExpect(jsonPath("$.detail").value("Fotoğraf okunamadı."));
	}

	private void assertNotFound(ResultActions response) throws Exception {
		response.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

}
