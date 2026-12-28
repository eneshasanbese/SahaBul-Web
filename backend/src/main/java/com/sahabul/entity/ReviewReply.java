package com.sahabul.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "review_replies")
@Getter
@Setter
@NoArgsConstructor
public class ReviewReply extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private Review review;

	@ManyToOne(fetch = FetchType.LAZY)
	private User author;

	@Column(name = "is_business_reply")
	private boolean businessReply;

	private String text;

	private Instant removedAt;

}
