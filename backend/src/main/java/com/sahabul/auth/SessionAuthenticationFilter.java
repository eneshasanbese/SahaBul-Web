package com.sahabul.auth;

import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.UnauthorizedException;
import com.sahabul.service.interfaces.ISessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * {@code Authorization: Bearer <anahtar>} başlığından giriş yapan kullanıcıyı bulur.
 * Bean yapılmaz; yapılırsa Spring Boot onu sunucuya da kaydeder ve filtre iki kez çalışır.
 */
@RequiredArgsConstructor
public class SessionAuthenticationFilter extends OncePerRequestFilter {

	private static final String SCHEME = "Bearer";

	private final ISessionService sessionService;

	private final SecurityErrorHandler errorHandler;

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String token = readToken(request);
		if (token != null) {
			try {
				CurrentUser user = sessionService.authenticate(token)
						.orElseThrow(() -> new UnauthorizedException(ErrorCode.UNAUTHENTICATED));
				signIn(user);
			} catch (RuntimeException exception) {
				// Veritabanı hatası da dahil; istek controller'a gitmeden hata cevabı yazılır
				errorHandler.handleError(request, response, exception);
				return;
			}
		}
		chain.doFilter(request, response);
	}

	/** Başlık yoksa veya {@code Bearer} değilse {@code null}: istek girişsiz sayılır. */
	private static String readToken(HttpServletRequest request) {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header == null) {
			return null;
		}
		String[] parts = header.strip().split(" +", 2);
		if (!parts[0].equalsIgnoreCase(SCHEME)) {
			return null;
		}
		return parts.length == 2 ? parts[1] : "";
	}

	private static void signIn(CurrentUser user) {
		List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name()));
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, authorities));
		SecurityContextHolder.setContext(context);
	}

}
