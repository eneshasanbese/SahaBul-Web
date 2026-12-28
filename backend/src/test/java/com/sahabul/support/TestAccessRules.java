package com.sahabul.support;

import com.sahabul.auth.AccessRule;
import com.sahabul.auth.AccessRules;
import com.sahabul.enums.UserRole;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;

/** Asıl izin listesinin sonuna test adreslerini ekler. {@code @Primary}, asıl listenin yerine bunun kullanılmasını sağlar. */
@TestComponent
@Primary
public class TestAccessRules extends AccessRules {

	@Override
	public List<AccessRule> all() {
		List<AccessRule> rules = new ArrayList<>(super.all());
		rules.add(AccessRule.open(HttpMethod.GET, "/api/test/open"));
		rules.add(AccessRule.allow(HttpMethod.POST, "/api/test/player", UserRole.PLAYER));
		rules.add(AccessRule.open(HttpMethod.POST, "/api/test/form"));
		rules.add(AccessRule.open(HttpMethod.GET, "/api/test/page"));
		rules.add(AccessRule.open(HttpMethod.GET, "/api/test/number"));
		rules.add(AccessRule.open(HttpMethod.POST, "/api/test/users"));
		rules.add(AccessRule.open(HttpMethod.GET, "/api/test/errors/{name}"));
		return rules;
	}

}
