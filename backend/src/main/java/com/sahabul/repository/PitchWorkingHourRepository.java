package com.sahabul.repository;

import com.sahabul.entity.PitchWorkingHour;
import java.util.Collection;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PitchWorkingHourRepository extends JpaRepository<PitchWorkingHour, Long> {

	/** Verilen sahalardan çalışma saati girilmiş olanlar. */
	@Query("select distinct h.pitch.id from PitchWorkingHour h where h.pitch.id in :pitchIds")
	Set<Long> findPitchIdsWithHours(Collection<Long> pitchIds);

}
