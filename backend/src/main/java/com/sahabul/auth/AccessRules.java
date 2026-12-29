package com.sahabul.auth;

import static com.sahabul.auth.AccessRule.allow;
import static com.sahabul.auth.AccessRule.open;
import static com.sahabul.enums.UserRole.ADMIN;
import static com.sahabul.enums.UserRole.EMPLOYEE;
import static com.sahabul.enums.UserRole.OWNER;
import static com.sahabul.enums.UserRole.PLAYER;
import static org.springframework.http.HttpMethod.DELETE;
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
				allow(PUT, "/api/account/password", UserRole.values()),

				// Bildirim
				allow(GET, "/api/notifications", PLAYER, OWNER, EMPLOYEE),
				allow(GET, "/api/notifications/unread-count", PLAYER, OWNER, EMPLOYEE),
				allow(POST, "/api/notifications/{id}/read", PLAYER, OWNER, EMPLOYEE),
				allow(POST, "/api/notifications/read-all", PLAYER, OWNER, EMPLOYEE),
				allow(PUT, "/api/notifications/device-token", PLAYER, OWNER, EMPLOYEE),

				// İşletme
				open(GET, "/api/provinces"),
				allow(GET, "/api/business", OWNER),
				allow(PUT, "/api/business", OWNER),
				allow(PUT, "/api/business/application", OWNER),
				allow(GET, "/api/admin/businesses", ADMIN),
				allow(GET, "/api/admin/businesses/pending-count", ADMIN),
				allow(GET, "/api/admin/businesses/{id}", ADMIN),
				allow(POST, "/api/admin/businesses/{id}/approve", ADMIN),
				allow(POST, "/api/admin/businesses/{id}/reject", ADMIN),

				// Saha
				allow(GET, "/api/business/pitches", OWNER, EMPLOYEE),
				allow(POST, "/api/business/pitches", OWNER),
				allow(GET, "/api/business/pitches/{id}", OWNER, EMPLOYEE),
				allow(PUT, "/api/business/pitches/{id}", OWNER, EMPLOYEE),
				allow(PUT, "/api/business/pitches/{id}/prices", OWNER),
				allow(POST, "/api/business/pitches/{id}/publish", OWNER),
				allow(POST, "/api/business/pitches/{id}/unpublish", OWNER),
				allow(POST, "/api/business/pitches/{id}/photos", OWNER, EMPLOYEE),
				allow(DELETE, "/api/business/pitches/{id}/photos/{photoId}", OWNER, EMPLOYEE),
				allow(POST, "/api/business/pitches/{id}/photos/{photoId}/cover", OWNER, EMPLOYEE),
				open(GET, "/api/photos/{id}"),
				open(GET, "/api/photos/{id}/thumbnail"));
	}

}
