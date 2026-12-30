package com.sahabul.repository;

import com.sahabul.entity.JoinRequest;
import com.sahabul.enums.JoinRequestStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface JoinRequestRepository extends JpaRepository<JoinRequest, Long> {

	/** Cevap bekleyen istek ile oynanacak veya süren maça kabul edilmiş istek. */
	String IS_ACTIVE = """
			(r.status = PENDING and b.startsAt >= :earliestMatch
				or r.status = ACCEPTED and b.status = CONFIRMED and b.startsAt > :lastEndedStart)
			""";

	/** Bir satırın veya ilanın istek sayısı. */
	interface RequestCount {

		Long getId();

		int getTotal();

	}

	/** Verilen ilanlarda, kabul edilmiş isteği olan satırlar ve istek sayıları. */
	@Query("""
			select r.adPosition.id as id, count(r) as total from JoinRequest r
			where r.ad.id in :adIds and r.status = ACCEPTED group by r.adPosition.id""")
	List<RequestCount> countAcceptedByPosition(Collection<Long> adIds);

	/** Verilen ilanlardan cevap bekleyen isteği olanlar ve istek sayıları. */
	@Query("""
			select r.ad.id as id, count(r) as total from JoinRequest r
			where r.ad.id in :adIds and r.status = PENDING group by r.ad.id""")
	List<RequestCount> countPendingByAd(Collection<Long> adIds);

	/** İsteğin ilanı. İlan kilitlenmeden istek okunmasın diye yalnız kimlik döner. */
	@Query("select r.ad.id from JoinRequest r where r.id = :id")
	Optional<Long> findAdId(Long id);

	Optional<JoinRequest> findByAdIdAndPlayerId(Long adId, Long playerId);

	boolean existsByAdIdAndPlayerId(Long adId, Long playerId);

	long countByAdId(Long adId);

	long countByAdPositionIdAndStatus(Long adPositionId, JoinRequestStatus status);

	/** İlanın verilen durumlardaki istekleri, geliş sırasıyla; gönderen oyuncular da okunur. */
	@Query("select r from JoinRequest r join fetch r.player where r.ad.id = :adId and r.status in :statuses order by r.id")
	List<JoinRequest> findOfAd(Long adId, Collection<JoinRequestStatus> statuses);

	/**
	 * Oyuncunun gönderdiği istekler: önce bekleyenler ile oynanacak ve süren maçlar, yakından uzağa; sonra kalanlar,
	 * yeniden eskiye. {@code earliestMatch}: {@code AdRule.earliestMatch}; {@code lastEndedStart}: şimdi biten maçın
	 * başlangıcı.
	 */
	@Query(value = """
			select r from JoinRequest r join fetch r.adPosition join fetch r.ad a join fetch a.booking b
				join fetch b.pitch p join fetch p.business z join fetch z.district
			where r.player.id = :playerId
			order by case when\s""" + IS_ACTIVE + " then 0 else 1 end, case when " + IS_ACTIVE
			+ " then b.startsAt end, b.startsAt desc, r.id desc",
			countQuery = "select count(r) from JoinRequest r where r.player.id = :playerId")
	Page<JoinRequest> findOf(Long playerId, Instant earliestMatch, Instant lastEndedStart, Pageable pageable);

	/** Oyuncunun cevap bekleyen istekleri ve kabul edildiği, başlamamış maçlar; saha ve işletmesiyle. */
	@Query("""
			select r from JoinRequest r join fetch r.ad a join fetch a.booking b join fetch b.pitch p
				join fetch p.business
			where r.player.id = :playerId
				and (r.status = PENDING and b.startsAt >= :earliestMatch
					or r.status = ACCEPTED and b.status = CONFIRMED and b.startsAt > :now)""")
	List<JoinRequest> findBlockersOf(Long playerId, Instant earliestMatch, Instant now);

}
