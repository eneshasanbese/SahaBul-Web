package com.sahabul.integration.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.entity.District;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkishText;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/** {@code @Transactional}, her testin eklediği kayıtları test bitince geri alır. */
@Tag("integration")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class TurkishSearchTest {

	@Autowired
	private EntityManager entityManager;

	// Sıralama: iller veritabanında hazırdır, Flyway yükler

	@Test
	@DisplayName("İller sıralanınca Iğdır, Isparta, İstanbul ve İzmir art arda gelir (FR-22)")
	void sortsDotlessLetterBeforeDottedLetter() {
		String query = "select p.name from Province p order by p.name";

		List<String> provinces = entityManager.createQuery(query, String.class).getResultList();

		// containsSequence, aralarına başka il girmesine izin vermez
		assertThat(provinces).containsSequence("Iğdır", "Isparta", "İstanbul", "İzmir");
	}

	@Test
	@DisplayName("Çanakkale, Bursa'dan sonra ve Denizli'den önce gelir (FR-22)")
	void sortsCedillaBetweenCAndD() {
		String query = "select p.name from Province p order by p.name";

		List<String> provinces = entityManager.createQuery(query, String.class).getResultList();

		// containsSubsequence yalnız sıraya bakar, aralarında başka il olabilir
		assertThat(provinces).containsSubsequence("Bursa", "Çanakkale", "Denizli");
	}

	// Arama

	@Test
	@DisplayName("ILG araması yalnız Ilgaz ve Ilgın ilçelerini bulur (FR-22)")
	void dotlessSearchFindsOnlyDotlessNames() {
		// Baştaki ve sondaki boşluklar bilerek yazıldı, aramayı etkilememeli
		String searchKey = TurkishText.searchKey("  ILG ");

		// locate, aranan metin adın içinde geçiyorsa 0'dan büyük bir sayı döner
		List<String> districts = entityManager
				.createQuery("select d.name from District d where locate(:key, lower(d.name)) > 0 order by d.name",
						String.class)
				.setParameter("key", searchKey)
				.getResultList();

		assertThat(districts).containsExactly("Ilgaz", "Ilgın");
	}

	@Test
	@DisplayName("Büyük harfli işletme adı küçük harfle aranınca bulunur (FR-22)")
	void findsBusinessByLowerCaseName() {
		saveBusiness("IŞIK Halı Saha");

		List<String> found = searchBusinesses("ışık");

		assertThat(found).containsExactly("IŞIK Halı Saha");
	}

	@Test
	@DisplayName("Noktalı i ile arama, noktasız ı içeren adı bulmaz (FR-22)")
	void doesNotMixDottedAndDotlessLetters() {
		saveBusiness("IŞIK Halı Saha");

		List<String> found = searchBusinesses("işik");

		assertThat(found).isEmpty();
	}

	@Test
	@DisplayName("Yüzde işareti her adı bulan bir joker sayılmaz (FR-22)")
	void doesNotTreatPercentAsWildcard() {
		saveBusiness("IŞIK Halı Saha");

		// SQL'in LIKE aramasında % "herhangi bir metin" demektir, burada düz karakterdir
		List<String> found = searchBusinesses("%");

		assertThat(found).isEmpty();
	}

	// Yardımcılar

	private List<String> searchBusinesses(String text) {
		return entityManager
				.createQuery("select b.name from Business b where locate(:key, lower(b.name)) > 0 order by b.name",
						String.class)
				.setParameter("key", TurkishText.searchKey(text))
				.getResultList();
	}

	/** İşletmeyi, zorunlu olan sahibi ve ilçesiyle birlikte kaydeder. */
	private void saveBusiness(String name) {
		User owner = new User();
		owner.setFullName("Örnek Sahip");
		owner.setEmail("sahip@example.com");
		owner.setPhone("+905000000001");
		owner.setPasswordHash("x");
		owner.setRole(UserRole.OWNER);
		owner.setStatus(UserStatus.ACTIVE);
		entityManager.persist(owner);

		District district = entityManager
				.createQuery("select d from District d where d.name = 'Kadıköy'", District.class)
				.getSingleResult();

		Business business = new Business();
		business.setOwner(owner);
		business.setDistrict(district);
		business.setName(name);
		business.setPhone("+902120000000");
		business.setAddress("Örnek Cadde 1");
		business.setTaxNumber("1234567890");
		business.setStatus(BusinessStatus.PENDING);
		business.setSubmittedAt(Instant.parse("2027-01-01T09:00:00Z"));
		entityManager.persist(business);

		// Bekleyen kayıtları hemen veritabanına yazar; arama sorgusu onları görür
		entityManager.flush();
	}

}
