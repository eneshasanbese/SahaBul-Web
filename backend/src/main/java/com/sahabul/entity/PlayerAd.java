package com.sahabul.entity;

import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "player_ads")
@Getter
@Setter
@NoArgsConstructor
public class PlayerAd extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private Booking booking;

	private String note;

	@Enumerated(EnumType.STRING)
	private AdStatus status;

	@Enumerated(EnumType.STRING)
	private AdCloseReason closeReason;

}
