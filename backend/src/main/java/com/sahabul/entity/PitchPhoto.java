package com.sahabul.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "pitch_photos")
@Getter
@Setter
@NoArgsConstructor
public class PitchPhoto extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private Pitch pitch;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private int sortOrder;

	private byte[] image;

	private byte[] thumbnail;

}
