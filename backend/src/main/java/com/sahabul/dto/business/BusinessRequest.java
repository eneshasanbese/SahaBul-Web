package com.sahabul.dto.business;

import com.sahabul.util.Texts;
import com.sahabul.validation.ValidBusinessPhone;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Onaylı işletmenin yeni bilgileri. Vergi numarası değiştirilemediği için yoktur (FR-68). */
public record BusinessRequest(
		@NotBlank(message = "İşletme adını yaz.")
		@Size(max = 150, message = "İşletme adı en çok 150 karakter olabilir.") String name,
		@ValidBusinessPhone String phone,
		@NotNull(message = "İlçe seç.") Long districtId,
		@NotBlank(message = "Açık adresi yaz.")
		@Size(max = 500, message = "Açık adres en çok 500 karakter olabilir.") String address) {

	public BusinessRequest {
		name = Texts.strip(name);
		phone = Texts.strip(phone);
		address = Texts.strip(address);
	}

}
