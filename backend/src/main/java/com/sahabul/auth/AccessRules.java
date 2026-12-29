package com.sahabul.auth;

import static com.sahabul.auth.AccessRule.allow;
import static com.sahabul.auth.AccessRule.open;
import static com.sahabul.enums.UserRole.EMPLOYEE;
import static com.sahabul.enums.UserRole.OWNER;
import static com.sahabul.enums.UserRole.PLAYER;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.sahabul.enums.UserRole;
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
				open(GET, "/api/health"),

				// Hesap
				open(POST, "/api/auth/register"),
				open(POST, "/api/auth/register/verify"),
				open(POST, "/api/auth/login"),
				open(POST, "/api/auth/password-reset"),
				open(POST, "/api/auth/password-reset/verify"),
				open(POST, "/api/auth/password-reset/confirm"),
				allow(POST, "/api/auth/logout", UserRole.values()),
				allow(GET, "/api/account", UserRole.values()),
				allow(PUT, "/api/account/name", PLAYER, OWNER, EMPLOYEE),
				allow(PUT, "/api/account/phone", PLAYER, OWNER, EMPLOYEE),
				allow(PUT, "/api/account/password", UserRole.values()));
	}

}
