package com.sahabul.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "pitch_working_hours")
@Getter
@Setter
@NoArgsConstructor
public class PitchWorkingHour extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private Pitch pitch;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private int dayOfWeek;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private Integer openHour;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private Integer closeHour;

	private LocalDate validFrom;

}
