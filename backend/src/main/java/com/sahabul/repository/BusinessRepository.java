package com.sahabul.repository;

import com.sahabul.entity.Business;
import com.sahabul.enums.BusinessStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusinessRepository extends JpaRepository<Business, Long> {

	boolean existsByOwnerIdAndStatus(Long ownerId, BusinessStatus status);

}
