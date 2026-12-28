package com.sahabul.unit.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.dto.PageResponse;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** Toplam 5 kayıt ikişerli sayfalanır: 0. ve 1. sayfada 2'şer, 2. sayfada 1 kayıt vardır. */
class PageResponseTest {

	@Test
	@DisplayName("Sayfa cevabı kayıtları ve sayfa bilgilerini taşır")
	void carriesItemsAndPageInfo() {
		Page<String> page = new PageImpl<>(List.of("C", "D"), PageRequest.of(1, 2), 5);

		PageResponse<String> response = PageResponse.of(page);

		assertThat(response.items()).containsExactly("C", "D");
		assertThat(response.page()).isEqualTo(1);
		assertThat(response.size()).isEqualTo(2);
		assertThat(response.totalItems()).isEqualTo(5);
	}

	@Test
	@DisplayName("Ortadaki sayfanın devamı vardır")
	void middlePageHasNext() {
		Page<String> middlePage = new PageImpl<>(List.of("C", "D"), PageRequest.of(1, 2), 5);

		PageResponse<String> response = PageResponse.of(middlePage);

		assertThat(response.hasNext()).isTrue();
	}

	@Test
	@DisplayName("Son sayfanın devamı yoktur")
	void lastPageHasNoNext() {
		Page<String> lastPage = new PageImpl<>(List.of("E"), PageRequest.of(2, 2), 5);

		PageResponse<String> response = PageResponse.of(lastPage);

		assertThat(response.hasNext()).isFalse();
	}

}
