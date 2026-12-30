package com.sahabul.repository;

import com.sahabul.entity.SlotClosure;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SlotClosureRepository extends JpaRepository<SlotClosure, Long> {

	/** Kapatılmış bir saat. */
	interface ClosedSlot {

		Long getPitchId();

		Instant getStartsAt();

	}

	/** Sahaların {@code start} ile {@code end} arasında başlayan kapalı saatleri; {@code end} dahil değildir. */
	@Query("""
			select c.pitch.id as pitchId, c.startsAt as startsAt from SlotClosure c
			where c.pitch.id in :pitchIds and c.startsAt >= :start and c.startsAt < :end""")
	List<ClosedSlot> findClosed(Collection<Long> pitchIds, Instant start, Instant end);

	/** Sahanın {@code start} ile {@code end} arasında başlayan kapalı saatleri; {@code end} dahil değildir. */
	@Query("""
			select c from SlotClosure c
			where c.pitch.id = :pitchId and c.startsAt >= :start and c.startsAt < :end""")
	List<SlotClosure> findBetween(Long pitchId, Instant start, Instant end);

	boolean existsByPitchIdAndStartsAt(Long pitchId, Instant startsAt);

	Optional<SlotClosure> findByIdAndPitchId(Long id, Long pitchId);

}
