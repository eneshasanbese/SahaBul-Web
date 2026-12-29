package com.sahabul;

import java.util.Locale;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class SahabulApplication {

	public static void main(String[] args) {
		// Türkçe bilgisayarda "HIGH" küçük harfe "hıgh" diye çevrilir ve FCM bunu tanımaz; dil bunun için sabittir
		Locale.setDefault(Locale.ROOT);
		SpringApplication.run(SahabulApplication.class, args);
	}

}
