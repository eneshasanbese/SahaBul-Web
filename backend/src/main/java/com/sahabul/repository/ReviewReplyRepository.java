package com.sahabul.repository;

import com.sahabul.entity.ReviewReply;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReviewReplyRepository extends JpaRepository<ReviewReply, Long> {

	/** Verilen yorumların kaldırılmamış cevapları, yazanlarıyla; eskiden yeniye. */
	@Query("""
			select r from ReviewReply r join fetch r.author
			where r.review.id in :reviewIds and r.removedAt is null
			order by r.createdAt, r.id""")
	List<ReviewReply> findVisible(Collection<Long> reviewIds);

	/** Cevabın yorumu. Yorum kilitlenmeden cevap okunmasın diye yalnız kimlik döner. */
	@Query("select r.review.id from ReviewReply r where r.id = :id")
	Optional<Long> findReviewId(Long id);

	/** Kişinin yorumdaki en yeni kaldırılmamış cevabı. */
	Optional<ReviewReply> findFirstByReviewIdAndAuthorIdAndRemovedAtIsNullOrderByIdDesc(Long reviewId, Long authorId);

}
