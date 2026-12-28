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
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, AccessRules accessRules, ISessionService sessionService,
			SecurityErrorHandler errorHandler) throws Exception {
		return http
				.csrf(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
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
