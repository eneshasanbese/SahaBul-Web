package com.sahabul.repository;

import com.sahabul.entity.Employee;
import java.time.Instant;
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

	/** İşletmede şu an çalışanlar, işe giriş sırasıyla; kullanıcıları da okunur. */
	@Query("""
			select e from Employee e join fetch e.user
			where e.business.id = :businessId and e.endedAt is null order by e.id""")
	List<Employee> findCurrent(Long businessId);

	/** Çalışanın kullanıcısı; iş bitmişse de döner. İşletme farklıysa boştur. */
	@Query("select e.user.id from Employee e where e.id = :id and e.business.id = :businessId")
	Optional<Long> findUserId(Long id, Long businessId);

	/** Kişinin süren işinin başladığı an. */
	@Query("select e.createdAt from Employee e where e.user.id = :userId and e.endedAt is null")
	Optional<Instant> findCurrentStart(Long userId);

}
