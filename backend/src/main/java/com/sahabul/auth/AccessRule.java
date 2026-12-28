package com.sahabul.auth;

import com.sahabul.enums.UserRole;
import java.util.Set;
import org.springframework.http.HttpMethod;

/** Bir adresin kuralı: {@code open} ise herkese, değilse yalnız {@code roles} içindeki rollere açıktır. */
public record AccessRule(HttpMethod method, String pattern, boolean open, Set<UserRole> roles) {

	/** Girişsiz de açık adres. */
	public static AccessRule open(HttpMethod method, String pattern) {
		return new AccessRule(method, pattern, true, Set.of());
	}

	/** Yalnız verilen rollere açık adres. */
	public static AccessRule allow(HttpMethod method, String pattern, UserRole... roles) {
		if (roles.length == 0) {
			throw new IllegalArgumentException("Rol yazılmadı: " + method + " " + pattern);
		}
		return new AccessRule(method, pattern, false, Set.of(roles));
	}

}
