package com.sahabul.integration;

import com.sahabul.support.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Tag("integration")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SahabulApplicationTests {

	@Test
	@DisplayName("Uygulama hatasız açılır")
	void contextLoads() {
		// Uygulamayı, bu metottan önce @SpringBootTest açar; açılamazsa test buraya gelmeden başarısız olur
	}

}
