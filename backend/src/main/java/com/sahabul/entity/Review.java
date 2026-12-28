package com.sahabul.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "reviews")
@Getter
@Setter
@NoArgsConstructor
public class Review extends BaseEntity {

	@OneToOne(fetch = FetchType.LAZY)
	private Booking booking;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private int rating;

	private String comment;

	private Instant removedAt;

}
