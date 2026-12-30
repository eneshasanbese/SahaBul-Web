package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.ad.AdDetailResponse;
import com.sahabul.dto.ad.JoinRequestCardResponse;
import com.sahabul.dto.ad.JoinRequestCreateRequest;

/**
 * Katılma istekleri. İşlemler ilanın güncel ayrıntısını döndürür. İstek zaten istenen durumdaysa hiçbir şey değişmez;
 * başka durumdaysa {@code JOIN_REQUEST_CHANGED} hatası alınır.
 */
public interface IJoinRequestService {

	/** Oyuncunun gönderdiği bütün istekler (FR-73). */
	PageResponse<JoinRequestCardResponse> listOwn(CurrentUser currentUser, PageQuery page);

	/** Oyuncu, başkasının ilanındaki dolmamış satıra istek gönderir (FR-51). */
	AdDetailResponse send(CurrentUser currentUser, Long adId, JoinRequestCreateRequest request);

	/** Gönderen, cevaplanmamış isteğini geri çeker (FR-51). */
	AdDetailResponse withdraw(CurrentUser currentUser, Long requestId);

	/** Kabul edilmiş oyuncu katılımından vazgeçer (FR-54). */
	AdDetailResponse leave(CurrentUser currentUser, Long requestId);

	/** İlan sahibi isteği kabul eder; son yer de dolarsa ilan dolar (FR-52). */
	AdDetailResponse accept(CurrentUser currentUser, Long requestId);

	/** İlan sahibi isteği reddeder (FR-52). */
	AdDetailResponse reject(CurrentUser currentUser, Long requestId);

	/** İlan sahibi kabul ettiği oyuncuyu çıkarır (FR-72). */
	AdDetailResponse remove(CurrentUser currentUser, Long requestId);

}
