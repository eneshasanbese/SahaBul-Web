package com.sahabul.integration.discovery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.FavoriteRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class FavoriteTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private FavoriteRepository favoriteRepository;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	private String player;

	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		player = testUsers.login(testUsers.create(UserRole.PLAYER));
	}

	// Listeleme

	@Test
	@DisplayName("Oyuncu yalnız kendi favorilerini görür; son eklenen üsttedir (FR-24)")
	void listsNewestFirst() throws Exception {
		Pitch secondPitch = testBusinesses.addPublishedPitch(business);
		String otherPlayer = testUsers.login(testUsers.create(UserRole.PLAYER));
		add(player, secondPitch);
		add(player, pitch);
		add(otherPlayer, secondPitch);

		list(player, "").andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].id", contains(idOf(pitch), idOf(secondPitch))))
				.andExpect(jsonPath("$.items[0].businessName").value("Örnek Halı Saha"))
				.andExpect(jsonPath("$.items[0].lowestPrice").value(900.0))
				.andExpect(jsonPath("$.items[0].slotPrice").value((Object) null))
				.andExpect(jsonPath("$.items[0].visible").value(true));
	}

	@Test
	@DisplayName("Favorisi olmayan oyuncuya boş liste gelir (FR-24)")
	void listsNothing() throws Exception {
		list(player, "").andExpect(status().isOk()).andExpect(jsonPath("$.items", empty()))
				.andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	@DisplayName("Favoriler sayfa sayfa gelir (FR-24)")
	void splitsPages() throws Exception {
		add(player, pitch);
		add(player, testBusinesses.addPublishedPitch(business));
		add(player, testBusinesses.addPublishedPitch(business));

		list(player, "?size=2").andExpect(jsonPath("$.items", hasSize(2)))
				.andExpect(jsonPath("$.hasNext").value(true));
		list(player, "?size=2&page=1").andExpect(jsonPath("$.items[*].id", contains(idOf(pitch))))
				.andExpect(jsonPath("$.totalItems").value(3));
	}

	@Test
	@DisplayName("Oyunculara görünmeyen saha listede fiyatsız kalır, görünür olunca eski hâline döner (FR-24)")
	void keepsHiddenPitch() throws Exception {
		add(player, pitch);

		jdbc.update("UPDATE pitches SET is_published = false");
		list(player, "").andExpect(jsonPath("$.items[0].id").value(idOf(pitch)))
				.andExpect(jsonPath("$.items[0].visible").value(false))
				.andExpect(jsonPath("$.items[0].lowestPrice").value((Object) null))
				.andExpect(jsonPath("$.items[0].highestPrice").value((Object) null));

		jdbc.update("UPDATE pitches SET is_published = true");
		list(player, "").andExpect(jsonPath("$.items[0].visible").value(true))
				.andExpect(jsonPath("$.items[0].highestPrice").value(1800.0));
	}

	@Test
	@DisplayName("Sorgu sayısı 1 ve 4 favoride aynıdır")
	void usesSameQueryCount() throws Exception {
		add(player, pitch);
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);

		statistics.clear();
		list(player, "");
		long queriesForOne = statistics.getPrepareStatementCount();
		for (int i = 0; i < 3; i++) {
			// Her saha başka işletmenindir; işletme ve sahip ayrı ayrı okunursa sorgu sayısı artar
			add(player, testBusinesses.addPublishedPitch(testBusinesses.create()));
		}
		statistics.clear();
		list(player, "").andExpect(jsonPath("$.items", hasSize(4)));

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(queriesForOne);
	}

	// Ekleme ve çıkarma

	@Test
	@DisplayName("Yeniden eklemek ikinci kayıt açmaz ve sırayı değiştirmez (FR-24)")
	void ignoresSecondAdd() throws Exception {
		Pitch secondPitch = testBusinesses.addPublishedPitch(business);
		add(player, pitch);
		add(player, secondPitch);
		add(player, pitch);

		list(player, "").andExpect(jsonPath("$.items[*].id", contains(idOf(secondPitch), idOf(pitch))));
	}

	@Test
	@DisplayName("Çıkarma yalnız o oyuncunun favorisini siler; olmayanı çıkarmak hata vermez (FR-24)")
	void removes() throws Exception {
		String otherPlayer = testUsers.login(testUsers.create(UserRole.PLAYER));
		Pitch secondPitch = testBusinesses.addPublishedPitch(business);
		add(player, pitch);
		add(player, secondPitch);
		add(otherPlayer, pitch);

		remove(player, pitch).andExpect(status().isNoContent());
		remove(player, pitch).andExpect(status().isNoContent());

		list(player, "").andExpect(jsonPath("$.items[*].id", contains(idOf(secondPitch))));
		list(otherPlayer, "").andExpect(jsonPath("$.items[*].id", contains(idOf(pitch))));
	}

	@Test
	@DisplayName("Oyunculara görünmeyen saha da favorilerden çıkarılır (FR-24)")
	void removesHiddenPitch() throws Exception {
		add(player, pitch);
		jdbc.update("UPDATE pitches SET is_published = false");

		remove(player, pitch).andExpect(status().isNoContent());

		assertThat(favoriteRepository.count()).isZero();
	}

	@Test
	@DisplayName("Aynı anda gelen 8 ekleme isteğinin hepsi başarılıdır, tek kayıt oluşur (FR-24)")
	void savesOneOfSimultaneousAdds() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			List<Future<Integer>> responses = new ArrayList<>();
			for (int i = 0; i < 8; i++) {
				responses.add(executor.submit(() -> mvc.perform(put("/api/favorites/" + pitch.getId())
						.header("Authorization", player)).andReturn().getResponse().getStatus()));
			}
			for (Future<Integer> response : responses) {
				assertThat(response.get(30, TimeUnit.SECONDS)).isEqualTo(204);
			}
		}

		assertThat(favoriteRepository.count()).isEqualTo(1);
	}

	// Yetki

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = "PLAYER", mode = EnumSource.Mode.EXCLUDE)
	@DisplayName("Favorileri yalnız oyuncu kullanır (FR-10, FR-24)")
	void rejectsOtherRoles(UserRole role) throws Exception {
		String user = testUsers.login(testUsers.create(role));

		list(user, "").andExpect(status().isForbidden());
		mvc.perform(put("/api/favorites/" + pitch.getId()).header("Authorization", user))
				.andExpect(status().isForbidden());
		remove(user, pitch).andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("Favoriler giriş ister (FR-09)")
	void needsLogin() throws Exception {
		mvc.perform(get("/api/favorites")).andExpect(status().isUnauthorized());
		mvc.perform(put("/api/favorites/" + pitch.getId())).andExpect(status().isUnauthorized());
		mvc.perform(delete("/api/favorites/" + pitch.getId())).andExpect(status().isUnauthorized());
	}

	// Yardımcılar

	private ResultActions list(String authorization, String query) throws Exception {
		return mvc.perform(get("/api/favorites" + query).header("Authorization", authorization));
	}

	private void add(String authorization, Pitch added) throws Exception {
		mvc.perform(put("/api/favorites/" + added.getId()).header("Authorization", authorization))
				.andExpect(status().isNoContent());
	}

	private ResultActions remove(String authorization, Pitch removed) throws Exception {
		return mvc.perform(delete("/api/favorites/" + removed.getId()).header("Authorization", authorization));
	}

	private int idOf(Pitch wanted) {
		return wanted.getId().intValue();
	}

}
