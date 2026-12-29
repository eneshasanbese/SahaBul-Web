package com.sahabul.repository;

import com.sahabul.dto.business.BusinessSummaryResponse;
import com.sahabul.entity.Business;
import com.sahabul.enums.BusinessStatus;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
 * {@code lock...} sorguları işletmenin satırını transaction bitene kadar kilitler. Başvurunun durumunu
 * değiştiren her işlem onu bu sorgulardan biriyle okur; aynı anda gelen ikinci işlem ilkinin sonucunu görür.
 */
public interface BusinessRepository extends JpaRepository<Business, Long> {

	boolean existsByOwnerIdAndStatus(Long ownerId, BusinessStatus status);

	long countByStatus(BusinessStatus status);

	@Query("select b from Business b join fetch b.district d join fetch d.province where b.owner.id = :ownerId")
	Optional<Business> findByOwner(Long ownerId);

	@Query("""
			select b from Business b join fetch b.owner join fetch b.district d join fetch d.province
			where b.id = :id""")
	Optional<Business> findWithDetails(Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Business b where b.owner.id = :ownerId")
	Optional<Business> lockByOwner(Long ownerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Business b where b.id = :id")
	Optional<Business> lockById(Long id);

	/**
	 * Yöneticinin listesi. {@code searchKey} {@code TurkishText.searchKey}'den geçmiştir; boşsa her ad uyar.
	 * Sırayı {@code pageable} verir.
	 */
	@Query("""
			select new com.sahabul.dto.business.BusinessSummaryResponse(b.id, b.name, d.name, p.name, o.fullName,
				(o.suspendedAt is not null), (select count(pitch) from Pitch pitch where pitch.business = b),
				b.submittedAt, b.decidedAt)
			from Business b join b.owner o join b.district d join d.province p
			where b.status = :status and locate(:searchKey, lower(b.name)) > 0""")
	Page<BusinessSummaryResponse> search(BusinessStatus status, String searchKey, Pageable pageable);

}
