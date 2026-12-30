package com.sahabul.repository;

import com.sahabul.entity.Payment;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	Optional<Payment> findByRequestId(UUID requestId);

	/** Rezervasyonun alınmış ödemesi; en çok bir tanedir. */
	@Query("select p from Payment p where p.booking.id = :bookingId and p.status = SUCCEEDED")
	Optional<Payment> findSucceeded(Long bookingId);

}
