package com.sahabul.repository;

import com.sahabul.entity.Booking;
import com.sahabul.enums.BookingSource;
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
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface BookingRepository extends JpaRepository<Booking, Long> {

	/** Rapora giren rezervasyonun yalnız gereken alanları. */
	interface PlayedMatch {

		Long getPitchId();

		Instant getStartsAt();

		BookingSource getSource();

		BigDecimal getPrice();

	}

	/** Liste kartında gereken saha, işletme ve ilçe rezervasyonla birlikte okunur. */
	String SELECT_WITH_PLACE = """
			select b from Booking b join fetch b.pitch p join fetch p.business z join fetch z.district
			""";

	String IS_UPCOMING = " where b.player.id = :playerId and b.status = CONFIRMED and b.startsAt > :lastEndedStart ";

	String IS_PAST = " where b.player.id = :playerId and b.status = CONFIRMED and b.startsAt <= :lastEndedStart ";

	String IS_CANCELLED = " where b.player.id = :playerId and b.status = CANCELLED ";

	/** Oyuncunun maçı bitmemiş rezervasyonları. {@code lastEndedStart}: şimdi biten maçın başlangıcı. */
	@Query(value = SELECT_WITH_PLACE + IS_UPCOMING + "order by b.startsAt, b.id",
			countQuery = "select count(b) from Booking b" + IS_UPCOMING)
	Page<Booking> findUpcomingOf(Long playerId, Instant lastEndedStart, Pageable pageable);

	/** Oyuncunun maçı bitmiş rezervasyonları. */
	@Query(value = SELECT_WITH_PLACE + IS_PAST + "order by b.startsAt desc, b.id desc",
			countQuery = "select count(b) from Booking b" + IS_PAST)
	Page<Booking> findPastOf(Long playerId, Instant lastEndedStart, Pageable pageable);

	/** Oyuncunun iptal edilmiş rezervasyonları. */
	@Query(value = SELECT_WITH_PLACE + IS_CANCELLED + "order by b.startsAt desc, b.id desc",
			countQuery = "select count(b) from Booking b" + IS_CANCELLED)
	Page<Booking> findCancelledOf(Long playerId, Pageable pageable);

	/** Kaydı ayrıntı ekranında gereken her şeyle okur. Telefon rezervasyonunda oyuncu yoktur. */
	@Query("""
			select b from Booking b join fetch b.pitch p join fetch p.business z join fetch z.district d
				join fetch d.province left join fetch b.player
			where b.id = :id""")
	Optional<Booking> findDetail(Long id);

	/** Oyuncunun süresi dolmamış ayırması ve başlamamış rezervasyonları, saha ve işletmesiyle. */
	@Query("""
			select b from Booking b join fetch b.pitch p join fetch p.business
			where b.player.id = :playerId
				and (b.status = CONFIRMED and b.startsAt > :now or b.status = HELD and b.holdExpiresAt > :now)""")
	List<Booking> findBlockersOf(Long playerId, Instant now);

	/** Sahanın süresinde ödenmemiş ayırmalarını kapatır. */
	@Modifying
	@Query("""
			update Booking b set b.status = EXPIRED
			where b.pitch.id = :pitchId and b.status = HELD and b.holdExpiresAt <= :now""")
	void expireHolds(Long pitchId, Instant now);

	/** Oyuncunun ayırmasını, süresine bakmadan kapatır. */
	@Modifying
	@Query("update Booking b set b.status = EXPIRED where b.player.id = :playerId and b.status = HELD")
	void releaseHolds(Long playerId);

	/** Kaydı okur ve transaction bitene kadar kilitler. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Booking b where b.id = :id")
	Optional<Booking> lockById(Long id);

	/** Oyuncunun kendi kaydını okur ve transaction bitene kadar kilitler. Kayıt başkasınınsa boş döner. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Booking b where b.id = :id and b.player.id = :playerId")
	Optional<Booking> lockOwn(Long id, Long playerId);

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

	/** Sahaların {@code start} ile {@code end} arasında başlamış rezervasyonları; {@code end} dahil değildir. */
	@Query("""
			select b.pitch.id as pitchId, b.startsAt as startsAt, b.source as source, b.price as price
			from Booking b
			where b.pitch.id in :pitchIds and b.status = CONFIRMED
				and b.startsAt >= :start and b.startsAt < :end and b.startsAt <= :now""")
	List<PlayedMatch> findPlayed(Collection<Long> pitchIds, Instant start, Instant end, Instant now);

	/** Saatte rezervasyon veya ayırma var mı? Ayırmanın süresine bakmaz; {@link #expireHolds}'tan sonra çağrılır. */
	@Query("""
			select count(b) > 0 from Booking b
			where b.pitch.id = :pitchId and b.startsAt = :startsAt and b.status in (HELD, CONFIRMED)""")
	boolean existsActive(Long pitchId, Instant startsAt);

}
