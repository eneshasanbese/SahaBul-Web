package com.sahabul.repository;

import com.sahabul.entity.Employee;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

	/** Çalışanın süren işi. */
	interface CurrentJob {

		Long getBusinessId();

		boolean isOwnerSuspended();

	}

	@Query("""
			select e.business.id as businessId, (o.suspendedAt is not null) as ownerSuspended
			from Employee e join e.business.owner o
			where e.user.id = :userId and e.endedAt is null""")
	Optional<CurrentJob> findCurrentJob(Long userId);

	/** İşletmede şu an çalışanların kullanıcı kimlikleri. */
	@Query("select e.user.id from Employee e where e.business.id = :businessId and e.endedAt is null")
	List<Long> currentUserIds(Long businessId);

}
