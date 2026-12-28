package com.sahabul.entity;

import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "ad_positions")
@Getter
@Setter
@NoArgsConstructor
public class AdPosition extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private PlayerAd ad;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private int neededCount;

	@Enumerated(EnumType.STRING)
	private PlayerPosition position;

	@Enumerated(EnumType.STRING)
	private PlayerLevel level;

	private BigDecimal feePerPerson;

}
