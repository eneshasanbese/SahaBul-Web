package com.sahabul.config;

import com.sahabul.auth.AccessRule;
import com.sahabul.auth.AccessRules;
import com.sahabul.auth.SecurityErrorHandler;
import com.sahabul.auth.SessionAuthenticationFilter;
import com.sahabul.enums.UserRole;
import com.sahabul.service.interfaces.ISessionService;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

	/** Sayfa yalnız kendi sunucusundan kod, stil ve veri alır; {@code blob:} seçilen fotoğrafın önizlemesidir. */
	private static final String PAGE_POLICY = "default-src 'self'; img-src 'self' data: blob:; object-src 'none'; "
			+ "base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AccessRules accessRules, ISessionService sessionService,
			SecurityErrorHandler errorHandler) throws Exception {
		return http
				.csrf(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.headers(headers -> headers.contentSecurityPolicy(policy -> policy.policyDirectives(PAGE_POLICY)))
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(requests -> {
					// Sunucunun hata yönlendirmesi; izin verilmezse gerçek hata kodu yerine 401 döner
					requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
					for (AccessRule rule : accessRules.all()) {
						var address = requests.requestMatchers(rule.method(), rule.pattern());
						if (rule.open()) {
							address.permitAll();
						} else {
							address.hasAnyRole(rule.roles().stream().map(UserRole::name).toArray(String[]::new));
						}
					}
					requests.requestMatchers("/api/**").denyAll();
					// Kalan adresler web arayüzünün sayfaları ve dosyalarıdır; veri yalnız /api ile gelir
					requests.requestMatchers(HttpMethod.GET, "/**").permitAll();
					requests.anyRequest().denyAll();
				})
				.exceptionHandling(errors -> errors
						.authenticationEntryPoint(errorHandler)
						.accessDeniedHandler(errorHandler))
				.addFilterBefore(new SessionAuthenticationFilter(sessionService, errorHandler),
						UsernamePasswordAuthenticationFilter.class)
				.build();
	}

}
