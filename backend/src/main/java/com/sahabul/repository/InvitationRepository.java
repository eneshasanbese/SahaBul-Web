package com.sahabul.repository;

import com.sahabul.entity.Invitation;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
 * Davetin satırı, kişilerinin satırlarını da korur: kişiyi değiştiren her işlem önce {@code lock...} sorgularından
 * biriyle daveti kilitler. Kullanıcı da kilitlenecekse davetten sonra kilitlenir.
 */
public interface InvitationRepository extends JpaRepository<Invitation, Long> {

	@Query("select i from Invitation i where i.business.id = :businessId order by i.id desc")
	List<Invitation> findAllOf(Long businessId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from Invitation i where i.id = :id")
	Optional<Invitation> lockById(Long id);

	/** E-postaya gönderilmiş, süresi geçmemiş davetler. Aynı sırayla kilitlenir; iki istek birbirini kilitlemez. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select i from Invitation i
			where i.expiresAt > :now
				and exists (select 1 from InvitationRecipient r where r.invitation = i and r.email = :email)
			order by i.id""")
	List<Invitation> lockUnexpiredOf(String email, Instant now);

}
