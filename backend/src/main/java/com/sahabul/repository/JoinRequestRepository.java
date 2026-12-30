package com.sahabul.repository;

import com.sahabul.entity.JoinRequest;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface JoinRequestRepository extends JpaRepository<JoinRequest, Long> {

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

}
