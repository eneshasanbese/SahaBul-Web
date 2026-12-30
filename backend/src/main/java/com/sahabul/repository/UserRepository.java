package com.sahabul.repository;

import com.sahabul.dto.user.UserSummaryResponse;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
 * {@code lock...} sorguları kullanıcının satırını transaction bitene kadar kilitler; aynı satırı isteyen
 * diğer işlem bekler. Kullanıcıyı değiştiren her işlem onu bu sorgulardan biriyle okur.
 */
public interface UserRepository extends JpaRepository<User, Long> {

	String SELECT_SUMMARY = """
			select new com.sahabul.dto.user.UserSummaryResponse(u.id, u.fullName, u.email, u.role, u.status,
				u.suspendedAt, (exists (select 1 from Business b where b.owner = u and b.status = APPROVED)))
			from User u
			""";

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.email = :email")
	Optional<User> lockByEmail(String email);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.id = :id")
	Optional<User> lockById(Long id);

	/**
	 * Kullanıcı aktif ve askıda olmayan bir oyuncuysa satırını okur, değilse boş döner. Kilit paylaşımlıdır:
	 * oyuncunun rolünü veya askısını değiştiren işlem bitene kadar bekler, sonra yeni hâline bakar.
	 */
	@Lock(LockModeType.PESSIMISTIC_READ)
	@Query("""
			select u from User u
			where u.id = :id and u.role = PLAYER and u.status = ACTIVE and u.suspendedAt is null""")
	Optional<User> lockActivePlayer(Long id);

	/**
	 * Kullanıcının e-postası. Kullanıcı sonra kilitlenecekse nesnesi değil yalnız bu okunur; önceden okunmuş nesne
	 * kilitten sonra da eski hâlinde kalır.
	 */
	@Query("select u.email from User u where u.id = :id")
	Optional<String> findEmail(Long id);

	/** Numara, e-postası doğrulanmış bir hesapta mı? {@code exceptUserId} doluysa o hesaba bakılmaz. */
	@Query("""
			select count(u) > 0 from User u
			where u.phone = :phone and u.status <> UNVERIFIED
				and (:exceptUserId is null or u.id <> :exceptUserId)
			""")
	boolean isPhoneTaken(String phone, Long exceptUserId);

	/**
	 * Yöneticinin listesi: ad soyadında {@code nameKey} veya e-postasında {@code emailKey} geçen kullanıcılar, ada
	 * göre. Anahtarlar {@code TurkishText}'ten gelir; boş anahtar herkese uyar. Yönetici listelenmez.
	 */
	@Query(SELECT_SUMMARY + """
			where u.role <> ADMIN
				and (locate(:nameKey, lower(u.fullName)) > 0 or locate(:emailKey, u.email) > 0)
			order by u.fullName, u.id""")
	Page<UserSummaryResponse> search(String nameKey, String emailKey, Pageable pageable);

	@Query(SELECT_SUMMARY + "where u.id = :id")
	UserSummaryResponse findSummary(Long id);

	boolean existsByEmail(String email);

	boolean existsByRole(UserRole role);

}
