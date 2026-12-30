package com.sahabul.repository;

import com.sahabul.entity.Payment;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	Optional<Payment> findByRequestId(UUID requestId);

	/** Rezervasyonun alınmış ödemesi; en çok bir tanedir. */
	@Query("select p from Payment p where p.booking.id = :bookingId and p.status = SUCCEEDED")
	Optional<Payment> findSucceeded(Long bookingId);

	/**
	 * Sahaların {@code start} ile {@code end} arasında başlamış maçlarının ödemeleri, iadeleri düşülmüş olarak;
	 * {@code end} dahil değildir.
	 */
	@Query("""
			select coalesce(sum(p.amount - coalesce(r.amount, 0)), 0)
			from Payment p join p.booking b left join Refund r on r.payment = p
			where b.pitch.id in :pitchIds and p.status = SUCCEEDED
				and b.startsAt >= :start and b.startsAt < :end and b.startsAt <= :now""")
	BigDecimal sumNetAmount(Collection<Long> pitchIds, Instant start, Instant end, Instant now);

}
