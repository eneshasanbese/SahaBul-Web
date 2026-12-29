package com.sahabul.dto.business;

import com.sahabul.util.Texts;
import com.sahabul.validation.ValidBusinessPhone;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** İlk başvuru ve reddedilen başvurunun yeniden gönderilmesi. Kenardaki boşluklar doğrulamadan önce atılır. */
public record ApplicationRequest(
		@NotBlank(message = "İşletme adını yaz.")
		@Size(max = 150, message = "İşletme adı en çok 150 karakter olabilir.") String name,
		@ValidBusinessPhone String phone,
		@NotNull(message = "İlçe seç.") Long districtId,
		@NotBlank(message = "Açık adresi yaz.")
		@Size(max = 500, message = "Açık adres en çok 500 karakter olabilir.") String address,
		@NotBlank(message = "Vergi numarasını yaz.")
		@Pattern(regexp = "[0-9]*", message = "Yalnız rakam yaz.")
		@Size(max = 30, message = "Vergi numarası en çok 30 hane olabilir.") String taxNumber) {

	public ApplicationRequest {
		name = Texts.strip(name);
		phone = Texts.strip(phone);
		address = Texts.strip(address);
		taxNumber = Texts.strip(taxNumber);
	}

}
