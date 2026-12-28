package com.sahabul.entity;

import com.sahabul.enums.BusinessStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "businesses")
@Getter
@Setter
@NoArgsConstructor
public class Business extends BaseEntity {

	@OneToOne(fetch = FetchType.LAZY)
	private User owner;

	@ManyToOne(fetch = FetchType.LAZY)
	private District district;

	private String name;

	private String phone;

	private String address;

	private String taxNumber;

	@Enumerated(EnumType.STRING)
	private BusinessStatus status;

	private String rejectionReason;

	private Instant submittedAt;

	private Instant decidedAt;

}
