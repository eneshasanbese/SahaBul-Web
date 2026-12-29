package com.sahabul.repository;

import com.sahabul.entity.Pitch;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PitchRepository extends JpaRepository<Pitch, Long> {

	/**
	 * Aramanın koşulları. İlk iki satırdaki görünme koşulu {@code IPitchVisibilityService} ile aynıdır.
	 * {@code cast(... AS ...) IS NULL}: PostgreSQL boş parametrenin türünü kendisi bulamaz.
	 */
	String SEARCH_FROM = """
			FROM pitches p
			JOIN businesses b ON b.id = p.business_id
			JOIN users o ON o.id = b.owner_id
			JOIN districts d ON d.id = b.district_id
			LEFT JOIN LATERAL (
				SELECT round(avg(r.rating), 1) AS average, count(*) AS total
				FROM reviews r JOIN bookings k ON k.id = r.booking_id
				WHERE k.pitch_id = p.id AND r.removed_at IS NULL) rating ON true
			WHERE p.is_published AND b.status = 'APPROVED' AND o.suspended_at IS NULL
				AND num_nulls(p.weekday_day_price, p.weekday_evening_price, p.weekend_day_price,
					p.weekend_evening_price, p.evening_start_hour) = 0
				AND (position(:searchKey IN lower(b.name)) > 0 OR position(:searchKey IN lower(p.name)) > 0)
				AND (cast(:provinceId AS bigint) IS NULL OR d.province_id = :provinceId)
				AND (cast(:districtId AS bigint) IS NULL OR d.id = :districtId)
				AND (cast(:minRating AS int) IS NULL OR rating.average >= :minRating)
				AND (cast(:minPrice AS numeric) IS NULL OR least(p.weekday_day_price, p.weekday_evening_price,
					p.weekend_day_price, p.weekend_evening_price) >= :minPrice)
				AND (cast(:maxPrice AS numeric) IS NULL OR least(p.weekday_day_price, p.weekday_evening_price,
					p.weekend_day_price, p.weekend_evening_price) <= :maxPrice)
				AND (cast(:startsAt AS timestamptz) IS NULL OR (
					NOT EXISTS (SELECT 1 FROM slot_closures c WHERE c.pitch_id = p.id AND c.starts_at = :startsAt)
					AND NOT EXISTS (SELECT 1 FROM bookings k WHERE k.pitch_id = p.id AND k.starts_at = :startsAt
						AND (k.status = 'CONFIRMED' OR k.status = 'HELD' AND k.hold_expires_at > :now))))
			""";

	/**
	 * Oyunculara görünen ve filtrelere uyan sahaların kimlikleri, FR-22'deki sırayla. {@code searchKey}
	 * {@code TurkishText.searchKey}'den geçmiştir; diğer filtrelerin null olanı uygulanmaz. {@code startsAt}
	 * verilirse o saati dolu veya kapatılmış sahalar çıkarılır; çalışma saatine bakılmaz.
	 */
	@Query(nativeQuery = true, value = "SELECT p.id " + SEARCH_FROM
			+ "ORDER BY rating.average DESC NULLS LAST, rating.total DESC, b.name, p.name, p.id",
			countQuery = "SELECT count(*) " + SEARCH_FROM)
	Page<Long> search(String searchKey, Long provinceId, Long districtId, Integer minRating, BigDecimal minPrice,
			BigDecimal maxPrice, Instant startsAt, Instant now, Pageable pageable);

	/** Sahalar; işletmesi, sahibi, ilçesi ve iliyle birlikte. */
	@Query("""
			select p from Pitch p join fetch p.business b join fetch b.owner join fetch b.district d
				join fetch d.province
			where p.id in :ids""")
	List<Pitch> findWithBusiness(Collection<Long> ids);

	/** İşletmenin sahaları, ekleniş sırasıyla. */
	List<Pitch> findByBusinessIdOrderById(Long businessId);

	/** Sahanın işletmesinin kimliği; saha yoksa boştur. */
	@Query("select p.business.id from Pitch p where p.id = :id")
	Optional<Long> findBusinessId(Long id);

	/** Sahanın satırını transaction bitene kadar kilitler. Sahayı değiştiren her işlem onu bu sorguyla okur. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Pitch p where p.id = :id")
	Optional<Pitch> lockById(Long id);

}
