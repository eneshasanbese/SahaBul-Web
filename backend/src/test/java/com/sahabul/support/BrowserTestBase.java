package com.sahabul.support;

import com.sahabul.entity.User;
import com.sahabul.repository.UserRepository;
import java.io.File;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.extension.ExtendWith;
import org.openqa.selenium.By;
import org.openqa.selenium.ElementNotInteractableException;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeDriverService;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.remote.service.DriverFinder;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Selenium testlerinin ortak sınıfı. Backend'i boş bir portta, geçici veritabanıyla ve derlenmiş web sayfalarıyla
 * başlatır. Her test boş veritabanı ve yeni bir Chrome ile başlar; öğeler {@code data-testid} adıyla bulunur.
 */
@Tag("e2e")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestAds.class, TestComplaints.class,
		TestInvitations.class, FakeMailService.class, FakePushSender.class})
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ExtendWith(ScreenshotOnFailure.class)
public abstract class BrowserTestBase {

	protected static final String PASSWORD = "parola12";

	/** Sayfanın veya öğenin görünmesi en çok bu kadar beklenir. */
	private static final Duration MAX_WAIT = Duration.ofSeconds(10);

	@LocalServerPort
	private int port;

	@Autowired
	protected TestUsers testUsers;

	@Autowired
	protected TestBusinesses testBusinesses;

	@Autowired
	protected TestAds testAds;

	@Autowired
	protected TestComplaints testComplaints;

	@Autowired
	protected TestInvitations testInvitations;

	@Autowired
	protected FakeMailService mail;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JdbcTemplate jdbc;

	/** Chrome sürücüsü her testte değil, koşu başına bir kez aranır; internet yavaşsa bile testler beklemez. */
	private static final File DRIVER = new File(
			new DriverFinder(ChromeDriverService.createDefaultService(), new ChromeOptions()).getDriverPath());

	protected ChromeDriver driver;

	private WebDriverWait wait;

	@DynamicPropertySource
	static void useBuiltWebPages(DynamicPropertyRegistry registry) {
		registry.add("app.web.location", BuiltWebPages::location);
	}

	@BeforeEach
	void openBrowser() {
		jdbc.execute("TRUNCATE users CASCADE");
		mail.reset();

		ChromeOptions options = new ChromeOptions();
		options.addArguments("--window-size=1280,900");
		// Chrome'un parola uyarıları sayfanın önüne geçmesin
		options.setExperimentalOption("prefs", Map.of("credentials_enable_service", false,
				"profile.password_manager_leak_detection", false));
		// Pencere açılmaz; izlemek için: ./mvnw test -Pe2e -Dheadless=false
		if (!"false".equals(System.getProperty("headless"))) {
			options.addArguments("--headless");
		}
		ChromeDriverService service = new ChromeDriverService.Builder().usingDriverExecutable(DRIVER).build();
		driver = new ChromeDriver(service, options);
		wait = new WebDriverWait(driver, MAX_WAIT);
		// Beklerken sayfa yeniden çizilirse veya öğe henüz tıklanamıyorsa bir daha denenir
		wait.ignoring(StaleElementReferenceException.class, ElementNotInteractableException.class);
	}

	@AfterEach
	void closeBrowser() {
		if (driver != null) {
			driver.quit();
		}
	}

	// Test verisi

	/** Kullanıcının {@link #PASSWORD} ile formdan giriş yapabilmesini sağlar. */
	protected void givePassword(User user) {
		user.setPasswordHash(passwordEncoder.encode(PASSWORD));
		userRepository.save(user);
	}

	/** Formu doldurmadan giriş yapar; bundan sonra {@link #open} ile açılan sayfa bu kişinindir. */
	protected void loginAs(User user) {
		String token = testUsers.login(user).replace("Bearer ", "");
		open("/login");
		driver.executeScript("localStorage.setItem('sahabul.token', arguments[0])", token);
	}

	// Sayfada yapılanlar

	protected void open(String address) {
		driver.get("http://localhost:" + port + address);
	}

	/** Öğeyi görünene kadar bekler. */
	protected WebElement find(String testId) {
		return wait.until(ExpectedConditions.visibilityOfElementLocated(byTestId(testId)));
	}

	protected void click(String testId) {
		wait.until(browser -> {
			WebElement element = browser.findElement(byTestId(testId));
			// Selenium kendi kaydırırsa öğe sabit üst menünün altında kalabilir
			driver.executeScript("arguments[0].scrollIntoView({block: 'nearest'})", element);
			element.click();
			return true;
		});
	}

	protected void type(String testId, String text) {
		find(testId).sendKeys(text);
	}

	/** Açılır listeden, yazısı verilen seçeneği seçer. */
	protected void select(String testId, String text) {
		new Select(find(testId)).selectByVisibleText(text);
	}

	/** Öğede verilen yazı görünene kadar bekler; yazının önünde veya arkasında başka yazı olabilir. */
	protected void waitForText(String testId, String text) {
		wait.until(ExpectedConditions.textToBePresentInElementLocated(byTestId(testId), text));
	}

	/** Öğe sayfadan kalkana kadar bekler. */
	protected void waitUntilGone(String testId) {
		wait.until(ExpectedConditions.invisibilityOfElementLocated(byTestId(testId)));
	}

	/** Sayfanın adresi verilen adres olana kadar bekler; soru işaretinden sonrasına bakılmaz. */
	protected void waitForAddress(String address) {
		wait.until(ExpectedConditions.urlMatches("^http://localhost:" + port + address + "(\\?.*)?$"));
	}

	private By byTestId(String testId) {
		return By.cssSelector("[data-testid='" + testId + "']");
	}

}
