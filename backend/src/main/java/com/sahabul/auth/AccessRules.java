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
				allow(GET, "/api/business/pitches/{id}/working-hours", OWNER, EMPLOYEE),
				allow(PUT, "/api/business/pitches/{id}/working-hours", OWNER, EMPLOYEE),
				allow(POST, "/api/business/pitches/{id}/publish", OWNER),
				allow(POST, "/api/business/pitches/{id}/unpublish", OWNER),
				allow(POST, "/api/business/pitches/{id}/photos", OWNER, EMPLOYEE),
				allow(DELETE, "/api/business/pitches/{id}/photos/{photoId}", OWNER, EMPLOYEE),
				allow(POST, "/api/business/pitches/{id}/photos/{photoId}/cover", OWNER, EMPLOYEE),
				open(GET, "/api/photos/{id}"),
				open(GET, "/api/photos/{id}/thumbnail"),

				// Çalışan
				allow(GET, "/api/business/staff", OWNER),
				allow(POST, "/api/business/invitations", OWNER),
				allow(POST, "/api/business/invitation-recipients/{id}/resend", OWNER),
				allow(POST, "/api/business/invitation-recipients/{id}/cancel", OWNER),
				allow(POST, "/api/business/employees/{id}/remove", OWNER),
				open(POST, "/api/invitations/verify"),
				open(POST, "/api/invitations/accept"),
				allow(POST, "/api/invitations/accept-as-player", PLAYER),

				// Takvim
				allow(GET, "/api/business/calendar", OWNER, EMPLOYEE),
				allow(GET, "/api/admin/businesses/{id}/calendar", ADMIN),
				allow(GET, "/api/pitches/{id}/calendar", OWNER, EMPLOYEE, ADMIN),
				allow(POST, "/api/business/pitches/{id}/closures", OWNER, EMPLOYEE),
				allow(DELETE, "/api/business/pitches/{id}/closures/{closureId}", OWNER, EMPLOYEE),
				allow(POST, "/api/business/pitches/{id}/phone-bookings", OWNER, EMPLOYEE),

				// Saha arama ve favoriler
				open(GET, "/api/pitches"),
				open(GET, "/api/pitches/{id}"),
				open(GET, "/api/pitches/{id}/slots"),
				open(GET, "/api/pitches/{id}/reviews"),
				allow(GET, "/api/favorites", PLAYER),
				allow(PUT, "/api/favorites/{pitchId}", PLAYER),
				allow(DELETE, "/api/favorites/{pitchId}", PLAYER),

				// Saat ayırma ve ödeme
				allow(POST, "/api/bookings", PLAYER),
				allow(DELETE, "/api/bookings/{id}/hold", PLAYER),
				allow(POST, "/api/bookings/{id}/payments", PLAYER),
				allow(GET, "/api/bookings/{id}/payments/{requestId}", PLAYER),

				// Rezervasyon
				allow(GET, "/api/bookings", PLAYER),
				allow(GET, "/api/bookings/{id}", UserRole.values()),
				allow(POST, "/api/bookings/{id}/cancel", PLAYER),
				allow(POST, "/api/bookings/{id}/staff-cancel", OWNER, EMPLOYEE, ADMIN),

				// Değerlendirme
				allow(POST, "/api/bookings/{id}/review", PLAYER),
				allow(POST, "/api/reviews/{id}/replies", PLAYER, OWNER),

				// Oyuncu ilanı
				allow(GET, "/api/ads", PLAYER),
				allow(GET, "/api/ads/mine", PLAYER),
				allow(GET, "/api/ads/{id}", PLAYER),
				allow(POST, "/api/ads", PLAYER),
				allow(POST, "/api/ads/{id}/close", PLAYER),

				// Katılma isteği
				allow(POST, "/api/ads/{id}/requests", PLAYER),
				allow(GET, "/api/join-requests", PLAYER),
				allow(POST, "/api/join-requests/{id}/withdraw", PLAYER),
				allow(POST, "/api/join-requests/{id}/leave", PLAYER),
				allow(POST, "/api/join-requests/{id}/accept", PLAYER),
				allow(POST, "/api/join-requests/{id}/reject", PLAYER),
				allow(POST, "/api/join-requests/{id}/remove", PLAYER),

				// Kullanıcı yönetimi
				allow(GET, "/api/admin/users", ADMIN),
				allow(POST, "/api/admin/users/{id}/suspend", ADMIN),
				allow(POST, "/api/admin/users/{id}/reactivate", ADMIN),

				// Şikâyet
				allow(POST, "/api/reviews/{id}/complaints", PLAYER, OWNER, EMPLOYEE),
				allow(POST, "/api/replies/{id}/complaints", PLAYER, OWNER, EMPLOYEE),
				allow(POST, "/api/ads/{id}/complaints", PLAYER),
				allow(GET, "/api/admin/complaints", ADMIN),
				allow(GET, "/api/admin/complaints/pending-count", ADMIN),
				allow(GET, "/api/admin/complaints/{id}", ADMIN),
				allow(POST, "/api/admin/complaints/{id}/reject", ADMIN),
				allow(POST, "/api/admin/complaints/{id}/remove-content", ADMIN),

				// Rapor
				allow(GET, "/api/business/report", OWNER));
	}

}
