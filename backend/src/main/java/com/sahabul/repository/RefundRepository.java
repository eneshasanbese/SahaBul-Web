package com.sahabul.repository;

import com.sahabul.entity.Refund;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RefundRepository extends JpaRepository<Refund, Long> {

	@Query("select r from Refund r where r.payment.booking.id = :bookingId")
	Optional<Refund> findByBookingId(Long bookingId);

}
