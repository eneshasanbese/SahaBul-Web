package com.sahabul.auth;

import static com.sahabul.auth.AccessRule.open;
import static org.springframework.http.HttpMethod.GET;

import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Bütün adreslerin izin listesi; listede olmayan adres kimseye açılmaz.
 * İlk uyan kural geçerlidir: {@code /api/pitches/mine}, {@code /api/pitches/{id}}'den önce yazılır.
 */
@Component
public class AccessRules {

	public List<AccessRule> all() {
		return List.of(
				open(GET, "/api/health"));
	}

}
