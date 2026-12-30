package com.sahabul.support;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.AdPositionRepository;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.repository.PlayerAdRepository;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;

/** Testlere oyuncu ilanı, ilanın satırlarını ve katılma isteklerini hazırlar. */
@TestComponent
@RequiredArgsConstructor
public class TestAds {

	private final TestUsers testUsers;

	private final PlayerAdRepository playerAdRepository;

	private final AdPositionRepository adPositionRepository;

	private final JoinRequestRepository joinRequestRepository;

	/** Rezervasyona, satırı olmayan açık ilan kaydedilir. */
	public PlayerAd add(Booking booking) {
		PlayerAd ad = new PlayerAd();
		ad.setBooking(booking);
		ad.setStatus(AdStatus.OPEN);
		return playerAdRepository.save(ad);
	}

	/** Rezervasyona, bir forvet arayan açık ilan kaydedilir. */
	public PlayerAd addWithForward(Booking booking) {
		PlayerAd ad = add(booking);
		addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.INTERMEDIATE, 1);
		return ad;
	}

	/** İlana, kişi başı 150 TL'lik satır kaydedilir. */
	public AdPosition addPosition(PlayerAd ad, PlayerPosition position, PlayerLevel level, int neededCount) {
		AdPosition row = new AdPosition();
		row.setAd(ad);
		row.setPosition(position);
		row.setLevel(level);
		row.setNeededCount(neededCount);
		row.setFeePerPerson(new BigDecimal("150"));
		return adPositionRepository.save(row);
	}

	/** Yeni bir oyuncunun, satıra gönderdiği istek kaydedilir. */
	public JoinRequest addRequest(AdPosition row, JoinRequestStatus status) {
		return addRequest(row, testUsers.create(UserRole.PLAYER), status);
	}

	/** Verilen oyuncunun, satıra gönderdiği istek kaydedilir. */
	public JoinRequest addRequest(AdPosition row, User player, JoinRequestStatus status) {
		JoinRequest request = new JoinRequest();
		request.setAd(row.getAd());
		request.setAdPosition(row);
		request.setPlayer(player);
		request.setStatus(status);
		request.setStatusChangedAt(Instant.now());
		return joinRequestRepository.save(request);
	}

}
