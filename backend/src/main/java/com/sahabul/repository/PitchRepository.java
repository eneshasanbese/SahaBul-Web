package com.sahabul.repository;

import com.sahabul.entity.Pitch;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PitchRepository extends JpaRepository<Pitch, Long> {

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
