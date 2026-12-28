package com.sahabul.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** Sayfalı listelerin {@code page} ve {@code size} sorgu parametreleri. */
public record PageQuery(
		@Min(value = 0, message = "Sayfa numarası eksi olamaz.") Integer page,
		@Min(value = 1, message = "Sayfa boyutu 1 ile 50 arasında olmalı.")
		@Max(value = 50, message = "Sayfa boyutu 1 ile 50 arasında olmalı.") Integer size) {

	public PageQuery {
		if (page == null) {
			page = 0;
		}
		if (size == null) {
			size = 20;
		}
	}

	/** Sıralama eklemez; sırayı sorgunun kendisi verir. */
	public Pageable toPageable() {
		return PageRequest.of(page, size);
	}

}
