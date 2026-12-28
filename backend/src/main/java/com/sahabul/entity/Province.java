package com.sahabul.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** İl; kimliği plaka kodudur. Yalnız Flyway ile yüklenir, bu yüzden setter'ı yoktur. */
@Entity
@Table(name = "provinces")
@Getter
@NoArgsConstructor
public class Province {

	@Id
	private Long id;

	private Instant createdAt;

	private String name;

}
