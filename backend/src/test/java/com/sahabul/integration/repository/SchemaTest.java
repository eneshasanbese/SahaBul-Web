package com.sahabul.integration.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Session;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Table;
import jakarta.persistence.metamodel.EntityType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** {@code @Transactional}, her testin eklediği kayıtları test bitince geri alır. */
@Tag("integration")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class SchemaTest {

	/** Flyway'in kendi tablosu sayılmaz; yalnız projenin tabloları listelenir. */
	private static final String TABLE_NAMES_QUERY = """
			select tablename from pg_tables
			where schemaname = 'public' and tablename <> 'flyway_schema_history'
			""";

	/** Plaka sırasıyla illerin ilçe sayıları: ilk sayı 01 Adana'nın, son sayı 81 Düzce'nindir. */
	private static final List<Integer> DISTRICT_COUNTS = List.of(
			15, 9, 18, 8, 7, 25, 19, 9, 17, 20,
			8, 8, 7, 9, 11, 17, 12, 12, 14, 19,
			17, 9, 11, 9, 20, 14, 9, 16, 6, 5,
			15, 13, 13, 39, 30, 8, 20, 16, 8, 7,
			12, 31, 13, 13, 17, 11, 10, 13, 6, 8,
			6, 19, 12, 16, 17, 7, 9, 17, 11, 12,
			18, 8, 13, 6, 13, 14, 8, 8, 3, 6,
			9, 6, 7, 4, 6, 4, 6, 6, 4, 7,
			8);

	@Autowired
	private EntityManager entityManager;

	/** Entity kullanmadan, doğrudan SQL çalıştırır. */
	@Autowired
	private JdbcTemplate jdbcTemplate;

	// Tablolar

	@Test
	@DisplayName("Veritabanında 24 tablo vardır")
	void hasAllTables() {
		// Tabloları uygulama açılırken Flyway kurar
		List<String> tables = jdbcTemplate.queryForList(TABLE_NAMES_QUERY, String.class);

		assertThat(tables).hasSize(24);
	}

	@Test
	@DisplayName("Her tablonun bir entity sınıfı vardır")
	void everyTableHasItsEntity() {
		List<String> tables = jdbcTemplate.queryForList(TABLE_NAMES_QUERY, String.class);

		// Her entity'nin tablo adı, sınıfın üstündeki @Table(name = "...") yazısından okunur
		List<String> entityTables = new ArrayList<>();
		for (EntityType<?> entity : entityManager.getMetamodel().getEntities()) {
			Table table = entity.getJavaType().getAnnotation(Table.class);
			entityTables.add(table.name());
		}

		assertThat(entityTables).containsExactlyInAnyOrderElementsOf(tables);
	}

	// İl ve ilçe verisi

	@Test
	@DisplayName("81 il yüklenir")
	void loadsAllProvinces() {
		// İlleri uygulama açılırken Flyway yükler
		Integer provinceCount = jdbcTemplate.queryForObject("select count(*) from provinces", Integer.class);

		assertThat(provinceCount).isEqualTo(81);
	}

	@Test
	@DisplayName("973 ilçe yüklenir")
	void loadsAllDistricts() {
		// İlçeleri uygulama açılırken Flyway yükler
		Integer districtCount = jdbcTemplate.queryForObject("select count(*) from districts", Integer.class);

		assertThat(districtCount).isEqualTo(973);
	}

	@Test
	@DisplayName("Her ilin ilçe sayısı doğrudur")
	void everyProvinceHasItsOwnDistricts() {
		// İlin id'si plaka numarasıdır; "left join" ilçesi olmayan ili de 0 ile listeler
		String query = """
				select count(d.id) from provinces p left join districts d on d.province_id = p.id
				group by p.id order by p.id
				""";

		List<Integer> counts = jdbcTemplate.queryForList(query, Integer.class);

		assertThat(counts).isEqualTo(DISTRICT_COUNTS);
	}

	// Oluşturulma zamanı

	@Test
	@DisplayName("Boş bırakılan oluşturulma zamanı kayıt sırasında dolar")
	void fillsEmptyCreatedAtOnSave() {
		// createdAt bilerek verilmez
		Session session = newSession();

		Instant beforeSave = Instant.now();
		entityManager.persist(session);
		Instant afterSave = Instant.now();

		assertThat(session.getCreatedAt()).isBetween(beforeSave, afterSave);
	}

	@Test
	@DisplayName("Elle verilen oluşturulma zamanı değişmez")
	void keepsGivenCreatedAt() {
		// Şu andan farklı olduğu belli olan bir tarih verilir
		Instant givenTime = Instant.parse("2027-01-01T00:00:00Z");
		Session session = newSession();
		session.setCreatedAt(givenTime);

		// flush kaydı veritabanına yazar, clear bellektekini unutturur; find böylece veritabanından okur
		entityManager.persist(session);
		entityManager.flush();
		entityManager.clear();
		Session savedSession = entityManager.find(Session.class, session.getId());

		assertThat(savedSession.getCreatedAt()).isEqualTo(givenTime);
	}

	// Yardımcılar

	/** Kullanıcıyı kaydeder, onun için henüz kaydedilmemiş bir oturum hazırlar. */
	private Session newSession() {
		User user = new User();
		user.setFullName("Örnek Oyuncu");
		user.setEmail("oyuncu@example.com");
		user.setPhone("+905000000001");
		user.setPasswordHash("x");
		user.setRole(UserRole.PLAYER);
		user.setStatus(UserStatus.ACTIVE);
		entityManager.persist(user);

		Session session = new Session();
		session.setUser(user);
		session.setTokenHash("a".repeat(64)); // sütun tam 64 karakterdir
		session.setLastUsedAt(Instant.parse("2027-01-01T00:00:00Z"));
		return session;
	}

}
