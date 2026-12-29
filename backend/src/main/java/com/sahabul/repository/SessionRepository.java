package com.sahabul.repository;

import com.sahabul.entity.Session;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SessionRepository extends JpaRepository<Session, Long> {

	/** Oturumu ve kullanıcısını tek sorguda okur. */
	@Query("select s from Session s join fetch s.user where s.tokenHash = :tokenHash")
	Optional<Session> findWithUserByTokenHash(String tokenHash);

	@Modifying
	@Query("update Session s set s.lastUsedAt = :lastUsedAt where s.id = :id")
	void updateLastUsedAt(Long id, Instant lastUsedAt);

	@Modifying
	@Query("delete from Session s where s.id = :id")
	void deleteOne(Long id);

	@Modifying
	@Query("delete from Session s where s.user.id = :userId")
	void deleteAllOfUser(Long userId);

	@Modifying
	@Query("delete from Session s where s.lastUsedAt <= :limit")
	void deleteUnusedSince(Instant limit);

}
