package com.sahabul.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.openqa.selenium.OutputType;

/** Test düşünce, tarayıcı kapanmadan ekran görüntüsünü test raporunun yanına kaydeder. */
class ScreenshotOnFailure implements AfterTestExecutionCallback {

	/** Pipeline bu klasörü rapor olarak saklar. */
	private static final Path FOLDER = Path.of("target", "surefire-reports", "screenshots");

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	@Override
	public void afterTestExecution(ExtensionContext context) throws IOException {
		if (context.getExecutionException().isEmpty()) {
			return;
		}
		BrowserTestBase test = (BrowserTestBase) context.getRequiredTestInstance();
		String name = LocalDateTime.now().format(TIME) + "_" + context.getRequiredTestClass().getSimpleName() + "_"
				+ context.getRequiredTestMethod().getName() + ".png";

		Files.createDirectories(FOLDER);
		Path file = FOLDER.resolve(name);
		Files.write(file, test.driver.getScreenshotAs(OutputType.BYTES));
		System.out.println("Ekran görüntüsü: " + file + ", sayfa: " + test.driver.getCurrentUrl());
	}

}
