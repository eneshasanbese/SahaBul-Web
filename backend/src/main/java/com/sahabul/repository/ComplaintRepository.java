package com.sahabul.repository;

import com.sahabul.entity.Complaint;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

	/** Şikâyetin üç tür içeriği; her birinin yazanı, rezervasyonu, sahası ve işletmesiyle. */
	String SELECT_WITH_CONTENT = """
			select c from Complaint c
				left join fetch c.review v left join fetch v.booking vb left join fetch vb.player
					left join fetch vb.pitch vp left join fetch vp.business
				left join fetch c.reply y left join fetch y.author left join fetch y.review yv
					left join fetch yv.booking yb left join fetch yb.player left join fetch yb.pitch yp
					left join fetch yp.business
				left join fetch c.ad a left join fetch a.booking ab left join fetch ab.player
					left join fetch ab.pitch ap left join fetch ap.business az left join fetch az.district
			""";

	/** {@code type}, {@code ComplaintType}'ın adıdır; null ise bütün türler uyar. */
	String IS_OF_TYPE = """
			 and (:type is null or :type = 'REVIEW' and c.review is not null
				or :type = 'REPLY' and c.reply is not null or :type = 'AD' and c.ad is not null)
			""";

	/** Şikâyet edilen yorumun veya cevabın kimliği; diğeri null'dır. */
	interface ComplainedContent {

		Long getReviewId();

		Long getReplyId();

	}

	/** Kilitlenecek içeriğin kimliği: yorum (cevapta bağlı olduğu yorum) veya ilan; diğeri null'dır. */
	interface LockTarget {

		Long getReviewId();

		Long getAdId();

	}

	/** Bekleyen şikâyetler, eskiden yeniye. */
	@Query(value = SELECT_WITH_CONTENT + "where c.result is null" + IS_OF_TYPE + "order by c.createdAt, c.id",
			countQuery = "select count(c) from Complaint c where c.result is null" + IS_OF_TYPE)
	Page<Complaint> findPending(String type, Pageable pageable);

	/** Sonuçlanan şikâyetler, sonuç tarihine göre yeniden eskiye. */
	@Query(value = SELECT_WITH_CONTENT + "where c.result is not null" + IS_OF_TYPE
			+ "order by c.resolvedAt desc, c.id desc",
			countQuery = "select count(c) from Complaint c where c.result is not null" + IS_OF_TYPE)
	Page<Complaint> findResolved(String type, Pageable pageable);

	@Query(SELECT_WITH_CONTENT + "where c.id = :id")
	Optional<Complaint> findDetail(Long id);

	long countByResultIsNull();

	/** Şikâyetin kendisi, içerik kilitlenmeden okunmasın diye yalnız kimlik döner. */
	@Query("""
			select coalesce(c.review.id, y.review.id) as reviewId, c.ad.id as adId
			from Complaint c left join c.reply y where c.id = :id""")
	Optional<LockTarget> findLockTarget(Long id);

	/** Kişinin verilen yorumlara ve onların cevaplarına yaptığı şikâyetler. */
	@Query("""
			select c.review.id as reviewId, c.reply.id as replyId from Complaint c left join c.reply y
			where c.reporter.id = :reporterId and (c.review.id in :reviewIds or y.review.id in :reviewIds)""")
	List<ComplainedContent> findOwn(Long reporterId, Collection<Long> reviewIds);

	boolean existsByReporterIdAndReviewId(Long reporterId, Long reviewId);

	boolean existsByReporterIdAndReplyId(Long reporterId, Long replyId);

	boolean existsByReporterIdAndAdId(Long reporterId, Long adId);

	@Query("select c from Complaint c where c.result is null and c.review.id = :reviewId order by c.id")
	List<Complaint> findPendingOfReview(Long reviewId);

	/** Yorumun bütün cevaplarının bekleyen şikâyetleri. */
	@Query("select c from Complaint c where c.result is null and c.reply.review.id = :reviewId order by c.id")
	List<Complaint> findPendingOfRepliesOf(Long reviewId);

	@Query("select c from Complaint c where c.result is null and c.reply.id = :replyId order by c.id")
	List<Complaint> findPendingOfReply(Long replyId);

	@Query("select c from Complaint c where c.result is null and c.ad.id = :adId order by c.id")
	List<Complaint> findPendingOfAd(Long adId);

}
