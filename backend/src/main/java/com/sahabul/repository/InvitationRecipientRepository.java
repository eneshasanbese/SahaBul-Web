package com.sahabul.repository;

import com.sahabul.entity.InvitationRecipient;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface InvitationRecipientRepository extends JpaRepository<InvitationRecipient, Long> {

	/** Verilen davetlerin kişileri, eklendikleri sırayla. */
	@Query("select r from InvitationRecipient r where r.invitation.id in :invitationIds order by r.id")
	List<InvitationRecipient> findAllOf(Collection<Long> invitationIds);

	/** Verilen davetlerde e-postanın iptal edilmemiş satırları. */
	@Query("""
			select r from InvitationRecipient r
			where r.invitation.id in :invitationIds and r.email = :email and r.cancelledAt is null
			order by r.id""")
	List<InvitationRecipient> findNotCancelled(Collection<Long> invitationIds, String email);

	/** Kişinin daveti. Davet kilitlenmeden kişi okunmasın diye yalnız kimlik döner; işletme farklıysa boştur. */
	@Query("""
			select r.invitation.id from InvitationRecipient r
			where r.id = :id and r.invitation.business.id = :businessId""")
	Optional<Long> findInvitationId(Long id, Long businessId);

	@Query("""
			select count(r) from InvitationRecipient r
			where r.invitation.id = :invitationId and r.acceptedAt is not null""")
	int countAccepted(Long invitationId);

	/** Kişiler kodun özetiyle bulunur; o sırada yeni kod verilmiş kişi, eski e-postası yüzünden işaretlenmez. */
	@Modifying
	@Query("""
			update InvitationRecipient r set r.codeSentAt = :sentAt
			where r.invitation.id = :invitationId and r.codeHash in :codeHashes""")
	void markAsSent(Long invitationId, Collection<String> codeHashes, Instant sentAt);

	@Modifying
	@Query("delete from InvitationRecipient r where r.invitation.id = :invitationId")
	void deleteAllOf(Long invitationId);

}
