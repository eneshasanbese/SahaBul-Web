package com.sahabul.entity;

import com.sahabul.enums.ComplaintReason;
import com.sahabul.enums.ComplaintResult;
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
@Table(name = "complaints")
@Getter
@Setter
@NoArgsConstructor
public class Complaint extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private User reporter;

	private String reporterName;

	@ManyToOne(fetch = FetchType.LAZY)
	private Review review;

	@ManyToOne(fetch = FetchType.LAZY)
	private ReviewReply reply;

	@ManyToOne(fetch = FetchType.LAZY)
	private PlayerAd ad;

	@Enumerated(EnumType.STRING)
	private ComplaintReason reason;

	private String description;

	@Enumerated(EnumType.STRING)
	private ComplaintResult result;

	private Instant resolvedAt;

}
