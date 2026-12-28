package com.sahabul.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "pitches")
@Getter
@Setter
@NoArgsConstructor
public class Pitch extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private Business business;

	private String name;

	private String description;

	@Column(name = "is_covered")
	private boolean covered;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private int playersPerSide;

	private boolean hasShower;

	private boolean hasParking;

	private BigDecimal weekdayDayPrice;

	private BigDecimal weekdayEveningPrice;

	private BigDecimal weekendDayPrice;

	private BigDecimal weekendEveningPrice;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private Integer eveningStartHour;

	@Column(name = "is_published")
	private boolean published;

}
