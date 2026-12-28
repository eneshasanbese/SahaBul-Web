package com.sahabul.integration.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.sahabul.auth.AccessRule;
import com.sahabul.auth.AccessRules;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.TestAccessRules;
import com.sahabul.support.TestControllerImpl;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * İzin listesindeki bütün adresleri tek tek dener. Listeye yeni adres eklenince
 * bu testler onu da kendiliğinden kapsar, burada değişiklik gerekmez.
 */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestControllerImpl.class, TestAccessRules.class})
@SpringBootTest
@AutoConfigureMockMvc
class AccessRulesTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private AccessRules accessRules;

	/** Spring'in, hangi adresi hangi controller metodunun karşıladığını tuttuğu tablo. */
	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping handlerMapping;

	@Test
	@DisplayName("Her controller adresi izin listesinde tam bir kez yazar, listede fazla adres yoktur (FR-10)")
	void everyAddressHasOneRule() {
		List<String> listedAddresses = new ArrayList<>();
		for (AccessRule rule : accessRules.all()) {
			listedAddresses.add(rule.method() + " " + rule.pattern());
		}

		List<String> controllerAddresses = new ArrayList<>();
		for (RequestMappingInfo mapping : handlerMapping.getHandlerMethods().keySet()) {
			HandlerMethod handler = handlerMapping.getHandlerMethods().get(mapping);
			// Spring'in kendi controller'ı (/error) sayılmaz
			if (handler.getBeanType().getName().startsWith("com.sahabul")) {
				for (RequestMethod method : mapping.getMethodsCondition().getMethods()) {
					for (String pattern : mapping.getPatternValues()) {
						controllerAddresses.add(method + " " + pattern);
					}
				}
			}
		}

		assertThat(listedAddresses).containsExactlyInAnyOrderElementsOf(controllerAddresses);
	}

	@Test
	@DisplayName("Herkese açık olmayan adreslerin hepsi oturum ister (FR-10)")
	void closedAddressesNeedSession() throws Exception {
		for (AccessRule rule : accessRules.all()) {
			if (rule.open()) {
				continue;
			}

			int status = mvc.perform(request(rule.method(), sampleAddress(rule))).andReturn().getResponse().getStatus();

			assertThat(status).as(rule.method() + " " + rule.pattern()).isEqualTo(401);
		}
	}

	@Test
	@DisplayName("Kapalı adresler, izin verilmeyen bütün rolleri reddeder (FR-10)")
	void closedAddressesRejectOtherRoles() throws Exception {
		for (UserRole role : UserRole.values()) {
			User user = testUsers.create(role);
			String authorization = testUsers.login(user);

			for (AccessRule rule : accessRules.all()) {
				if (rule.open() || rule.roles().contains(role)) {
					continue;
				}

				int status = mvc.perform(request(rule.method(), sampleAddress(rule)).header("Authorization", authorization))
						.andReturn().getResponse().getStatus();

				assertThat(status).as(role + ": " + rule.method() + " " + rule.pattern()).isEqualTo(403);
			}
		}
	}

	// Yardımcılar

	/** Adresteki {id} gibi yerlere 1 yazar: /api/pitches/{id} → /api/pitches/1 */
	private String sampleAddress(AccessRule rule) {
		return rule.pattern().replaceAll("\\{[^}]+}", "1");
	}

}
