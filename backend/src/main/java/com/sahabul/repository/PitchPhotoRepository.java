package com.sahabul.repository;

import com.sahabul.entity.PitchPhoto;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Fotoğraf dosyaları büyüktür; {@link #findImage} ve {@link #findThumbnail} dışındaki sorgular onları okumaz. */
public interface PitchPhotoRepository extends JpaRepository<PitchPhoto, Long> {

	/** Bir sahanın kapak fotoğrafı. */
	interface Cover {

		Long getPitchId();

		Long getPhotoId();

	}

	/** Tek bir fotoğraf dosyası. */
	interface PhotoFile {

		byte[] getContent();

	}

	/** Sahanın fotoğraflarının kimlikleri, sırayla; ilki kapaktır. */
	@Query("select f.id from PitchPhoto f where f.pitch.id = :pitchId order by f.sortOrder")
	List<Long> findIds(Long pitchId);

	@Query("""
			select f.pitch.id as pitchId, f.id as photoId from PitchPhoto f
			where f.pitch.id in :pitchIds and f.sortOrder = 1""")
	List<Cover> findCovers(Collection<Long> pitchIds);

	@Query("select f.image as content from PitchPhoto f where f.id = :id")
	Optional<PhotoFile> findImage(Long id);

	@Query("select f.thumbnail as content from PitchPhoto f where f.id = :id")
	Optional<PhotoFile> findThumbnail(Long id);

	/** Fotoğraf bu sahanın değilse boştur. */
	@Query("select f.sortOrder from PitchPhoto f where f.id = :id and f.pitch.id = :pitchId")
	Optional<Integer> findSortOrder(Long pitchId, Long id);

	@Modifying
	@Query("delete from PitchPhoto f where f.id = :id")
	void deleteOne(Long id);

	/** Silinen fotoğraftan sonrakileri birer sıra öne alır. */
	@Modifying
	@Query("""
			update PitchPhoto f set f.sortOrder = f.sortOrder - 1
			where f.pitch.id = :pitchId and f.sortOrder > :removedOrder""")
	void closeGap(Long pitchId, int removedOrder);

	/** Fotoğrafı başa alır, önündekileri birer sıra geriye iter. */
	@Modifying
	@Query("""
			update PitchPhoto f set f.sortOrder = case when f.id = :id then 1 else f.sortOrder + 1 end
			where f.pitch.id = :pitchId and f.sortOrder <= :currentOrder""")
	void moveToFront(Long pitchId, Long id, int currentOrder);

}
