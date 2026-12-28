package com.sahabul.entity;

import com.sahabul.enums.JoinRequestStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "join_requests")
@Getter
@Setter
@NoArgsConstructor
public class JoinRequest extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private PlayerAd ad;

	@ManyToOne(fetch = FetchType.LAZY)
	private AdPosition adPosition;

	@ManyToOne(fetch = FetchType.LAZY)
	private User player;

	@Enumerated(EnumType.STRING)
	private JoinRequestStatus status;

	private Instant statusChangedAt;

}
