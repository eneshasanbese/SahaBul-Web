package com.sahabul.repository;

import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** {@code earliestMatch}: {@code AdRule.earliestMatch}; maçı bundan önce başlayan ilan kapanmıştır. */
public interface PlayerAdRepository extends JpaRepository<PlayerAd, Long> {

	/** Kartta gereken rezervasyon, saha, işletme ve ilçe ilanla birlikte okunur. */
	String SELECT_WITH_PLACE = """
			select a from PlayerAd a join fetch a.booking b join fetch b.pitch p join fetch p.business z
				join fetch z.district d
			""";

	/** Mevki ve seviye, kalan yeri olan aynı satırda aranır (FR-50). */
	String IS_FOUND = """
			 from PlayerAd a join a.booking b join b.pitch.business.district d
			where a.status = OPEN and b.startsAt >= :earliestMatch and b.player.id <> :playerId
				and (:provinceId is null or d.province.id = :provinceId)
				and (:districtId is null or d.id = :districtId)
				and (cast(:from as timestamp) is null or b.startsAt >= :from and b.startsAt < :to)
				and exists (
					select 1 from AdPosition s
					where s.ad = a
						and (:position is null or s.position = :position or s.position = ANY)
						and (:level is null or s.level = :level)
						and s.neededCount > (
							select count(r) from JoinRequest r where r.adPosition = s and r.status = ACCEPTED))
			""";

	String IS_ACTIVE = "a.status <> CLOSED and b.startsAt >= :earliestMatch";

	/**
	 * Başkalarının açık ilanlarından filtrelere uyanların kimlikleri, maçı yakın olandan uzağa. Gönderilmeyen filtre
	 * null'dır; {@code from} ve {@code to} aranan günün başı ve sonudur.
	 */
	@Query(value = "select a.id" + IS_FOUND + "order by b.startsAt, a.id", countQuery = "select count(a)" + IS_FOUND)
	Page<Long> search(Long playerId, Instant earliestMatch, Long provinceId, Long districtId, Instant from, Instant to,
			PlayerPosition position, PlayerLevel level, Pageable pageable);

	@Query(SELECT_WITH_PLACE + "where a.id in :ids")
	List<PlayerAd> findWithPlace(Collection<Long> ids);

	/** Oyuncunun ilanları: önce süren ilanlar, maçı yakın olandan uzağa; sonra kapananlar, yeniden eskiye. */
	@Query(value = SELECT_WITH_PLACE + "where b.player.id = :playerId order by case when " + IS_ACTIVE
			+ " then 0 else 1 end, case when " + IS_ACTIVE + " then b.startsAt end, b.startsAt desc, a.id desc",
			countQuery = "select count(a) from PlayerAd a where a.booking.player.id = :playerId")
	Page<PlayerAd> findOf(Long playerId, Instant earliestMatch, Pageable pageable);

	@Query(SELECT_WITH_PLACE + "join fetch d.province join fetch b.player where a.id = :id")
	Optional<PlayerAd> findDetail(Long id);

	/** Verilen rezervasyonların süresi geçmemiş açık ve dolmuş ilanları. */
	@Query("select a from PlayerAd a join fetch a.booking b where b.id in :bookingIds and " + IS_ACTIVE)
	List<PlayerAd> findActive(Collection<Long> bookingIds, Instant earliestMatch);

	/** Oyuncunun süresi geçmemiş açık ilanları. */
	@Query(SELECT_WITH_PLACE + "where b.player.id = :playerId and a.status = OPEN and b.startsAt >= :earliestMatch")
	List<PlayerAd> findOpenOf(Long playerId, Instant earliestMatch);

	@Query("select count(a) > 0 from PlayerAd a where a.booking.id = :bookingId and a.status <> CLOSED")
	boolean existsNotClosed(Long bookingId);

	/** Oyuncunun kendi ilanını okur ve transaction bitene kadar kilitler. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from PlayerAd a where a.id = :id and a.booking.player.id = :playerId")
	Optional<PlayerAd> lockOwn(Long id, Long playerId);

	/** İlanı okur ve transaction bitene kadar kilitler. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from PlayerAd a where a.id = :id")
	Optional<PlayerAd> lockById(Long id);

	/** Rezervasyonun kapanmışlar dahil bütün ilanlarını okur ve transaction bitene kadar kilitler. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from PlayerAd a where a.booking.id = :bookingId order by a.id")
	List<PlayerAd> lockOfBooking(Long bookingId);

	/**
	 * Oyuncunun süren ilanlarını ve cevap bekleyen isteğinin bulunduğu ilanları okur, transaction bitene kadar
	 * kilitler. Aynı ilanları kilitleyen iki işlem birbirini karşılıklı beklemesin diye kilit sırası kimliktir.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from PlayerAd a join a.booking b where " + IS_ACTIVE + """
			 and (b.player.id = :playerId or exists (
				select 1 from JoinRequest r where r.ad = a and r.player.id = :playerId and r.status = PENDING))
			order by a.id""")
	List<PlayerAd> lockTouchedBy(Long playerId, Instant earliestMatch);

}
