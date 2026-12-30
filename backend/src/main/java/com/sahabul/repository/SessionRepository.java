package com.sahabul.repository;

import com.sahabul.entity.Session;
import com.sahabul.enums.UserRole;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SessionRepository extends JpaRepository<Session, Long> {

	/** Bildirim gidecek bir telefon. */
	interface PushTarget {

		Long getUserId();

		String getFcmToken();

	}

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

	/** Bu kişilerden rolü verilenlerden biri olanların, son kullanımı {@code limit}'ten sonra olan telefonları. */
	@Query("""
			select s.user.id as userId, s.fcmToken as fcmToken from Session s
			where s.user.id in :userIds and s.user.role in :roles
				and s.fcmToken is not null and s.lastUsedAt > :limit""")
	List<PushTarget> findPushTargets(Collection<Long> userIds, Collection<UserRole> roles, Instant limit);

	@Modifying
	@Query("update Session s set s.fcmToken = :fcmToken where s.id = :id")
	void updateFcmToken(Long id, String fcmToken);

	@Modifying
	@Query("update Session s set s.fcmToken = null where s.fcmToken in :fcmTokens")
	void clearFcmTokens(Collection<String> fcmTokens);

}
