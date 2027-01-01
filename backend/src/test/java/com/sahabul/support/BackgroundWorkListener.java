package com.sahabul.support;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.TestExecutionListener;

/**
 * Her testten önce, önceki testin arka planda süren işlerinin (telefon bildirimi gibi) bitmesini bekler.
 * Beklenmezse bu işler, test hazırlığındaki TRUNCATE ile veritabanında birbirini kilitleyebilir.
 * Spring açan bütün testlerde kendiliğinden çalışır; kaydı {@code META-INF/spring.factories} dosyasındadır.
 */
public class BackgroundWorkListener implements TestExecutionListener {

	private static final String EXECUTOR = "applicationTaskExecutor";

	@Override
	public void beforeTestMethod(TestContext testContext) {
		ApplicationContext context = testContext.getApplicationContext();
		if (!context.containsBean(EXECUTOR)) {
			return;
		}
		ThreadPoolTaskExecutor executor = context.getBean(EXECUTOR, ThreadPoolTaskExecutor.class);
		await("arka plandaki işlerin bitmesi").pollDelay(Duration.ZERO).pollInterval(Duration.ofMillis(10))
				.until(() -> executor.getActiveCount() == 0 && executor.getQueueSize() == 0);
	}

}
