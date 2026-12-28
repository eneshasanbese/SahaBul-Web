package com.sahabul.support;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/** Yalnız testlerde var olan adresler. */
public interface ITestController {

	/** Boş ad, iki kuralı birden bozar. */
	record FormRequest(
			@NotBlank(message = "Adını yaz.") @Size(min = 3, message = "Ad en az 3 harf olmalı.") String name,
			@Min(value = 1, message = "Kişi sayısı en az 1 olmalı.") int count) {
	}

	record UserRequest(String email, String phone) {
	}

	/** Herkese açıktır. */
	@GetMapping("/api/test/open")
	Map<String, Object> open(@AuthenticationPrincipal CurrentUser user);

	/** Yalnız oyuncuya açıktır. */
	@PostMapping("/api/test/player")
	Map<String, Object> player(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody FormRequest request);

	@PostMapping("/api/test/form")
	Map<String, Object> form(@Valid @RequestBody FormRequest request);

	@GetMapping("/api/test/page")
	Map<String, Object> page(@Valid PageQuery query);

	@GetMapping("/api/test/number")
	Map<String, Object> number(@RequestParam @Max(value = 5, message = "Sayı en çok 5 olmalı.") int value);

	/** Verilen e-posta ve telefonla bir oyuncu kaydeder; hiçbir kontrol yapmaz. */
	@PostMapping("/api/test/users")
	Map<String, Object> saveUser(@RequestBody UserRequest request);

	/** Adı verilen hatayı fırlatır. */
	@GetMapping("/api/test/errors/{name}")
	Map<String, Object> error(@PathVariable String name) throws Exception;

}
