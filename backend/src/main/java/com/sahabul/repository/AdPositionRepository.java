package com.sahabul.repository;

import com.sahabul.entity.AdPosition;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AdPositionRepository extends JpaRepository<AdPosition, Long> {

	/** Verilen ilanların satırları, yazılma sırasıyla. */
	@Query("select s from AdPosition s where s.ad.id in :adIds order by s.id")
	List<AdPosition> findOfAds(Collection<Long> adIds);

}
