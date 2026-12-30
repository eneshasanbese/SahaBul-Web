package com.sahabul.dto.ad;

import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import java.time.Instant;
import java.util.List;

/**
 * İlanın ayrıntısı. Telefon yalnız {@code myRequest} ve {@code participants} içinde, kabulden sonra döner (FR-53).
 *
 * @param own ilanı soran oyuncu mu açtı
 * @param closeReason yalnız ilan sahibinde dolu; ilan maça 30 dakikadan az kaldığı için kapandıysa {@code null}
 * @param lastHour maça 1 saatten az kaldı veya maç başladı; katılım artık değiştirilemez
 * @param myRequest soran oyuncunun isteği; ilan sahibinde ve istek göndermemiş oyuncuda {@code null}
 * @param requests cevap bekleyen istekler, geliş sırasıyla; ilan sahibi değilse {@code null}
 * @param participants kabul edilmiş oyuncular; ilan sahibi değilse {@code null}
 * @param totalRequestCount ilana gelmiş bütün istekler; ilan sahibi değilse {@code null}
 * @param complainable soran oyuncu ilanı şu an şikâyet edebilir mi
 * @param complained soran oyuncu ilanı şikâyet etmiş mi
 */
public record AdDetailResponse(Long id, boolean own, String ownerName, AdStatus status, AdCloseReason closeReason,
		String businessName, String pitchName, String districtName, String provinceName, Instant startsAt,
		boolean lastHour, boolean started, boolean ended, String note, List<AdPositionResponse> positions,
		MyJoinRequestResponse myRequest, List<PendingJoinRequestResponse> requests,
		List<ParticipantResponse> participants, Long totalRequestCount, boolean complainable, boolean complained) {
}
