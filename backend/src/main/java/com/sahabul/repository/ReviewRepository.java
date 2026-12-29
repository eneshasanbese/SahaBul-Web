package com.sahabul.repository;

import com.sahabul.entity.Review;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReviewRepository extends JpaRepository<Review, Long> {

	/** Bir sahanın ortalama puanı ve yorum sayısı. */
	interface Rating {

		Long getPitchId();

		BigDecimal getAverageRating();

		long getReviewCount();

	}

	/**
	 * Verilen sahalardan yorumu olanların puanları; kaldırılan yorumlar sayılmaz.
	 * Ortalamayı PostgreSQL yuvarlar: 4,65 → 4,7 (FR-46).
	 */
	@Query(nativeQuery = true, value = """
			SELECT b.pitch_id AS "pitchId", round(avg(r.rating), 1) AS "averageRating", count(*) AS "reviewCount"
			FROM reviews r JOIN bookings b ON b.id = r.booking_id
			WHERE r.removed_at IS NULL AND b.pitch_id IN (:pitchIds)
			GROUP BY b.pitch_id""")
	List<Rating> ratings(Collection<Long> pitchIds);

	/** Sahanın kaldırılmamış yorumları, yazan oyuncularıyla; yeniden eskiye. */
	@Query(value = """
			select r from Review r join fetch r.booking b join fetch b.player
			where b.pitch.id = :pitchId and r.removedAt is null
			order by r.createdAt desc, r.id desc""", countQuery = """
			select count(r) from Review r where r.booking.pitch.id = :pitchId and r.removedAt is null""")
	Page<Review> findVisible(Long pitchId, Pageable pageable);

}
