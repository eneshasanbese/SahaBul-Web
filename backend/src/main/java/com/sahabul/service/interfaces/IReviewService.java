package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.discovery.PitchReviewsResponse;
import com.sahabul.dto.discovery.ReviewResponse;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import java.util.List;

/**
 * Yorumları okuma. Kaldırılan yorum, onun cevapları ve kaldırılan cevap hiçbir metottan dönmez. {@code currentUser}
 * girişsiz istekte null'dır; şikâyet alanları ona göre dolar.
 */
public interface IReviewService {

	/**
	 * Sahanın yorumları, yeniden eskiye. Oyunculara görünmeyen sahanın yorumlarını yalnız kendi sahibi ve çalışanı
	 * görür.
	 */
	PitchReviewsResponse list(CurrentUser currentUser, Long pitchId, PageQuery page);

	/** Sahanın en yeni {@code count} yorumu. Sahanın işletmesi okunmuş olmalıdır. */
	List<ReviewResponse> latest(CurrentUser currentUser, Pitch pitch, int count);

	/** Tek yorum, kaldırılmamış cevaplarıyla. Yorumun kaldırılmamış olduğuna çağıran bakar. */
	ReviewResponse toResponse(CurrentUser currentUser, Review review);

}
