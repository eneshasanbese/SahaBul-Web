package com.sahabul.repository;

import com.sahabul.entity.Booking;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface BookingRepository extends JpaRepository<Booking, Long> {

	/** Sahanın süresinde ödenmemiş ayırmalarını kapatır. */
	@Modifying
	@Query("""
			update Booking b set b.status = EXPIRED
			where b.pitch.id = :pitchId and b.status = HELD and b.holdExpiresAt <= :now""")
	void expireHolds(Long pitchId, Instant now);

	/** Sahanın, verilen andan sonra başlayan rezervasyonları ve ayrılmış saatleri; oyuncuları da okunur. */
	@Query("""
			select b from Booking b left join fetch b.player
			where b.pitch.id = :pitchId and b.startsAt > :now and b.status in (HELD, CONFIRMED)
			order by b.startsAt""")
	List<Booking> findUpcoming(Long pitchId, Instant now);

	/**
	 * Sahanın {@code start} ile {@code end} arasında başlayan rezervasyonları ve süresi dolmamış ayırmaları;
	 * oyuncuları da okunur. {@code end} dahil değildir.
	 */
	@Query("""
			select b from Booking b left join fetch b.player
			where b.pitch.id = :pitchId and b.startsAt >= :start and b.startsAt < :end
				and (b.status = CONFIRMED or b.status = HELD and b.holdExpiresAt > :now)""")
	List<Booking> findActiveBetween(Long pitchId, Instant start, Instant end, Instant now);

	/** Saatte rezervasyon veya ayırma var mı? Ayırmanın süresine bakmaz; {@link #expireHolds}'tan sonra çağrılır. */
	@Query("""
			select count(b) > 0 from Booking b
			where b.pitch.id = :pitchId and b.startsAt = :startsAt and b.status in (HELD, CONFIRMED)""")
	boolean existsActive(Long pitchId, Instant startsAt);

}
