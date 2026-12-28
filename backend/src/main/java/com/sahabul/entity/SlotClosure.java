package com.sahabul.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "slot_closures")
@Getter
@Setter
@NoArgsConstructor
public class SlotClosure extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private Pitch pitch;

	private Instant startsAt;

	@ManyToOne(fetch = FetchType.LAZY)
	private User closedByUser;

	private String closedByName;

}
