package com.sahabul.repository;

import com.sahabul.entity.User;
import com.sahabul.entity.VerificationCode;
import com.sahabul.enums.CodePurpose;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface VerificationCodeRepository extends JpaRepository<VerificationCode, Long> {

	/** Kodun satırını kilitler; aynı anda gelen yanlış denemeler sırayla sayılır. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from VerificationCode c where c.user = :user and c.purpose = :purpose")
	Optional<VerificationCode> lockByUserAndPurpose(User user, CodePurpose purpose);

	@Modifying
	@Query("delete from VerificationCode c where c.user.id = :userId")
	void deleteAllOfUser(Long userId);

	@Modifying
	@Query("delete from VerificationCode c where c.expiresAt <= :now")
	void deleteExpired(Instant now);

}
