package com.sahabul.config;

import com.sahabul.util.TurkeyTime;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeConfig {

	/** Service'ler şu anki zamanı buradan okur; testler böylece saati değiştirebilir. */
	@Bean
	Clock clock() {
		return Clock.system(TurkeyTime.ZONE);
	}

}
