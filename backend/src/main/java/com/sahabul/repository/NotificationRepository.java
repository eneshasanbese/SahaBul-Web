package com.sahabul.repository;

import com.sahabul.entity.Notification;
import com.sahabul.enums.NotificationType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	/** Bir kişinin en yeni bildirimi. */
	interface NewestNotification {

		Long getUserId();

		Long getNotificationId();

	}

	/** Bir yorumun yapıldığı saha. */
	interface ReviewPitch {

		Long getReviewId();

		Long getPitchId();

	}

	/** Kişinin şimdiki rolünde gördüğü bildirimler: verilen türlerde, {@code since} anında ve sonrasında gelenler. */
	String IS_VISIBLE = " n.user.id = :userId and n.type in :types and n.createdAt >= :since ";

	@Query("select n from Notification n where" + IS_VISIBLE + "order by n.createdAt desc, n.id desc")
	Page<Notification> findVisible(Long userId, Collection<NotificationType> types, Instant since, Pageable pageable);

	@Query("select count(n) from Notification n where" + IS_VISIBLE + "and n.readAt is null")
	long countUnread(Long userId, Collection<NotificationType> types, Instant since);

	/** Okunmuş bildirimin zamanı değişmez. Kişinin böyle bir bildirimi yoksa 0 döner. */
	@Modifying
	@Query("""
			update Notification n set n.readAt = coalesce(n.readAt, :readAt)
			where n.id = :id and n.user.id = :userId""")
	int markAsRead(Long id, Long userId, Instant readAt);

	@Modifying
	@Query("update Notification n set n.readAt = :readAt where" + IS_VISIBLE + "and n.readAt is null")
	void markAllAsRead(Long userId, Collection<NotificationType> types, Instant since, Instant readAt);

	@Query("""
			select n.user.id as userId, max(n.id) as notificationId from Notification n
			where n.user.id in :userIds and n.type = :type and n.targetId = :targetId
			group by n.user.id""")
	List<NewestNotification> findNewest(Collection<Long> userIds, NotificationType type, Long targetId);

	@Query("select r.id as reviewId, r.booking.pitch.id as pitchId from Review r where r.id in :reviewIds")
	List<ReviewPitch> findPitchesOfReviews(Collection<Long> reviewIds);

}
