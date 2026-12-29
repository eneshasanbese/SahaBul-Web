package com.sahabul.repository;

import com.sahabul.entity.Favorite;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {

	/** Oyuncunun favori sahalarının kimlikleri; son eklenen baştadır. */
	@Query("select f.pitch.id from Favorite f where f.user.id = :userId order by f.createdAt desc, f.id desc")
	Page<Long> findPitchIds(Long userId, Pageable pageable);

	boolean existsByUserIdAndPitchId(Long userId, Long pitchId);

	/** Saha zaten favorideyse hiçbir şey yapmaz; aynı anda gelen iki istek de hata almaz. */
	@Modifying
	@Query(nativeQuery = true, value = """
			INSERT INTO favorites (user_id, pitch_id) VALUES (:userId, :pitchId)
			ON CONFLICT (user_id, pitch_id) DO NOTHING""")
	void add(Long userId, Long pitchId);

	@Modifying
	@Query("delete from Favorite f where f.user.id = :userId and f.pitch.id = :pitchId")
	void remove(Long userId, Long pitchId);

}
