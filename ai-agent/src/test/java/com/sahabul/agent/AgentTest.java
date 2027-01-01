package com.sahabul.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.agent.Answers.BugCheck;
import com.sahabul.agent.Answers.Cause;
import com.sahabul.agent.Answers.Diagnosis;
import com.sahabul.agent.Answers.ExistingTest;
import com.sahabul.agent.Answers.GapList;
import com.sahabul.agent.Answers.WrittenTest;
import com.sahabul.agent.TestRunner.Result;
import com.sahabul.agent.TestRunner.Status;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Ajanın akışı: yapay zekâ ve Maven yerine sırayla hazır cevap veren sahteleri kullanılır. */
class AgentTest {

	private static final Path REAL_PROMPTS = Path.of("..", "backend/src/test/resources/agent");

	private static final Result PASSED = new Result(Status.PASSED, "", "");

	private static final Result FAILED = new Result(Status.FAILED, "expected: 409 but was: 201", "");

	private static final Result NOT_COMPILED = new Result(Status.NOT_COMPILED, "cannot find symbol", "");

	private static final String TEST_FILE = ProjectFiles.TESTS + "/unit/agent/booking/FarDayTest.java";

	@TempDir
	private Path folder;

	private SampleProject project;

	private final Deque<Object> answers = new ArrayDeque<>();

	private final Deque<Result> results = new ArrayDeque<>();

	private final List<String> prompts = new ArrayList<>();

	/** Web arayüzü sorulduğunda verilen cevap; backend'in cevabı {@code answers} sırasındadır. */
	private GapList webGaps = gaps();

	/** Zaten sınandığı söylenen eksiklerin sınıf adları. */
	private final List<String> alreadyTested = new ArrayList<>();

	/** "Zaten sınanıyor" cevabında gösterilen test sınıfı. */
	private String shownTest = "BookingTest";

	@BeforeEach
	void createProject() throws IOException {
		project = new SampleProject(folder);
	}

	@Test
	@DisplayName("Geçen test projede kalır ve aşama geçer")
	void keepsPassingTest() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest")));
		results.add(PASSED);

		Outcome outcome = runAgent();

		assertThat(outcome.passed()).isTrue();
		assertThat(outcome.added).hasSize(1);
		assertThat(project.has(TEST_FILE)).isTrue();
	}

	@Test
	@DisplayName("Eksik test yoksa hiçbir şey yazılmaz ve aşama geçer")
	void passesWithoutGaps() {
		answers.add(gaps());

		assertThat(runAgent().passed()).isTrue();
	}

	@Test
	@DisplayName("Kendi hatasıyla düşen test bir kez düzeltilir")
	void fixesTestOnce() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest"), testError("FarDayTest")));
		results.addAll(List.of(NOT_COMPILED, PASSED));

		Outcome outcome = runAgent();

		assertThat(outcome.added).singleElement().satisfies(test -> assertThat(test.fix()).isNotNull());
	}

	@Test
	@DisplayName("Düzeltilen test yine düşerse silinir; çalışan test kalmadığı için aşama düşer")
	void removesTestAfterOneFix() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest"), testError("FarDayTest"),
				testError("FarDayTest")));
		results.addAll(List.of(NOT_COMPILED, NOT_COMPILED));

		Outcome outcome = runAgent();

		assertThat(outcome.removed).hasSize(1);
		assertThat(project.has(TEST_FILE)).isFalse();
		assertThat(outcome.stopReasons).containsExactly("Yazılan testlerin hiçbiri çalışmadı");
	}

	@Test
	@DisplayName("Test uygulama hatasını gösterirse yayın durur; test projeye eklenmez, kodu raporda durur")
	void stopsOnAppBug() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest"), appError("but was: 201"),
				confirmation(true), confirmation(true)));
		results.addAll(List.of(FAILED, FAILED));

		Outcome outcome = runAgent();

		assertThat(outcome.passed()).isFalse();
		assertThat(outcome.bugs).hasSize(1);
		assertThat(project.has(TEST_FILE)).isFalse();
		assertThat(reportOf(outcome)).contains("yayın yapılmaz", "class FarDayTest");
	}

	@Test
	@DisplayName("Uygulama hatası iki kontrolün birinde bile doğrulanmazsa hata sayılmaz, nedeni yazılır")
	void ignoresUnconfirmedBug() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest"), appError("but was: 201"),
				confirmation(true), confirmation(false)));
		results.addAll(List.of(FAILED, FAILED));

		Outcome outcome = runAgent();

		assertThat(outcome.bugs).isEmpty();
		assertThat(outcome.removed).singleElement()
			.satisfies(test -> assertThat(test.reason()).contains("doğrulanmadı", "Kod incelendi"));
		assertThat(project.has(TEST_FILE)).isFalse();
	}

	@Test
	@DisplayName("İkinci çalıştırmada geçen test uygulama hatası sayılmaz")
	void ignoresUnstableTest() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest"), appError("but was: 201")));
		results.addAll(List.of(FAILED, PASSED));

		Outcome outcome = runAgent();

		assertThat(outcome.bugs).isEmpty();
		assertThat(outcome.removed).hasSize(1);
		assertThat(project.has(TEST_FILE)).isFalse();
	}

	@Test
	@DisplayName("Yapay zekânın gösterdiği kanıt test çıktısında yoksa uygulama hatası sayılmaz")
	void requiresRealEvidence() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest"), appError("uydurma satır")));
		results.add(FAILED);

		assertThat(runAgent().bugs).isEmpty();
	}

	@Test
	@DisplayName("Derlenmeyen test uygulama hatası sayılmaz")
	void compileErrorIsNotAppBug() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest"), appError("cannot find symbol")));
		results.add(NOT_COMPILED);

		assertThat(runAgent().bugs).isEmpty();
	}

	@Test
	@DisplayName("Yasak kod dosyaya yazılmaz ve çalıştırılmaz")
	void neverRunsForbiddenCode() {
		String bad = SampleProject.code("FarDayTest").replace("assertThat(1)", "System.exit(0); assertThat(1)");
		answers.addAll(List.of(gaps("FarDayTest"), new WrittenTest(bad, "x"), unclear()));

		// Çalıştırılsaydı boş sonuç kuyruğu hata verirdi
		assertThat(runAgent().removed).hasSize(1);
	}

	@Test
	@DisplayName("Yapay zekâ daha çok önerse de en çok 5 test yazılır")
	void writesAtMostFiveTests() {
		answers.add(gaps("ATest", "BTest", "CTest", "DTest", "ETest", "FTest"));
		for (String name : List.of("ATest", "BTest", "CTest", "DTest", "ETest")) {
			answers.add(written(name));
			results.add(PASSED);
		}

		assertThat(runAgent().added).hasSize(5);
	}

	@Test
	@DisplayName("Backend ve web eksiklerinden sırayla birer tane alınır, toplam 5'i geçmez")
	void sharesLimitBetweenBackendAndWeb() throws IOException {
		project.write(ProjectFiles.TESTS + "/e2e/LoginPageTest.java", "class LoginPageTest { }\n");
		answers.add(gaps("ATest", "BTest", "CTest", "DTest", "ETest"));
		webGaps = new GapList(List.of(webGap("XTest"), webGap("YTest")));
		for (String name : List.of("ATest", "XTest", "BTest", "YTest", "CTest")) {
			answers.add(name.startsWith("X") || name.startsWith("Y") ? writtenForWeb(name) : written(name));
			results.add(PASSED);
		}

		assertThat(runAgent().added).extracting(test -> test.gap().className())
			.containsExactly("ATest", "XTest", "BTest", "YTest", "CTest");
	}

	@Test
	@DisplayName("Web sorusunda backend testi önerilirse yok sayılır")
	void ignoresOtherPartsGaps() {
		answers.add(gaps());
		webGaps = gaps("FarDayTest");

		Outcome outcome = runAgent();

		assertThat(outcome.added).isEmpty();
		assertThat(outcome.removed).isEmpty();
	}

	@Test
	@DisplayName("Var olan bir testin adıyla yeni test yazılmaz")
	void rejectsExistingName() {
		answers.add(gaps("BookingTest"));

		assertThat(runAgent().removed).singleElement()
			.satisfies(test -> assertThat(test.reason()).contains("zaten var"));
	}

	@Test
	@DisplayName("Mevcut bir testin sınadığı davranış için test yazılmaz; yerine sıradaki eksik alınır")
	void skipsAlreadyTestedGap() {
		answers.addAll(List.of(gaps("ATest", "BTest", "CTest", "DTest", "ETest", "FTest")));
		alreadyTested.add("ATest");
		for (String name : List.of("BTest", "CTest", "DTest", "ETest", "FTest")) {
			answers.add(written(name));
			results.add(PASSED);
		}

		Outcome outcome = runAgent();

		assertThat(outcome.added).extracting(test -> test.gap().className())
			.containsExactly("BTest", "CTest", "DTest", "ETest", "FTest");
		assertThat(outcome.removed).singleElement()
			.satisfies(test -> assertThat(test.reason()).contains("Zaten sınanıyor", "BookingTest"));
	}

	@Test
	@DisplayName("Bulunan eksiklerin hepsi zaten sınanıyorsa aşama geçer")
	void passesWhenEverythingIsTested() {
		answers.add(gaps("FarDayTest"));
		alreadyTested.add("FarDayTest");

		Outcome outcome = runAgent();

		assertThat(outcome.passed()).isTrue();
		assertThat(outcome.added).isEmpty();
	}

	@Test
	@DisplayName("Gösterilen test projede yoksa \"zaten sınanıyor\" cevabına uyulmaz")
	void ignoresMadeUpExistingTest() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest")));
		results.add(PASSED);
		alreadyTested.add("FarDayTest");
		shownTest = "UydurmaTest";

		assertThat(runAgent().added).hasSize(1);
	}

	@Test
	@DisplayName("Gemini yarıda cevap vermezse aşama düşer, yarım test bırakılmaz")
	void stopsWhenModelFails() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest"), new Model.ModelException("cevap yok")));
		results.add(FAILED);

		Outcome outcome = runAgent();

		assertThat(outcome.stopReasons).containsExactly("cevap yok");
		assertThat(project.has(TEST_FILE)).isFalse();
	}

	@Test
	@DisplayName("Sınır dolunca o ana kadar geçen testler geçerli sayılır")
	void keepsTestsWhenLimitIsReached() {
		answers.addAll(List.of(gaps("FarDayTest", "OtherTest"), written("FarDayTest"),
				new Budget.LimitReachedException("sınır doldu")));
		results.add(PASSED);

		Outcome outcome = runAgent();

		assertThat(outcome.passed()).isTrue();
		assertThat(outcome.added).hasSize(1);
		assertThat(outcome.notes).singleElement().asString().contains("sınır doldu");
	}

	@Test
	@DisplayName("Prompt'lara gereksinimler, kaynak kod ve reddedilen testler girer; gizli değer girmez")
	void fillsPromptsWithProject() {
		answers.addAll(List.of(gaps("FarDayTest"), written("FarDayTest")));
		results.add(PASSED);

		runAgent();

		assertThat(prompts.get(0)).contains(SampleProject.QUOTE, "class Booking", "ReddedilenTest")
			.doesNotContain("const App");
		assertThat(prompts.get(1)).contains(SampleProject.QUOTE, "const App", "ReddedilenTest")
			.doesNotContain("class Booking {");
		assertThat(prompts).noneMatch(prompt -> prompt.contains("cok-gizli"));
	}

	private Outcome runAgent() {
		Budget budget = new Budget(Limits.DEFAULT, Clock.systemUTC());
		return new Agent(new ProjectFiles(project.root, project.docs()), new AgentFiles(project.root),
				new Prompts(REAL_PROMPTS), new FakeModel(), new FakeRunner(), budget, "ReddedilenTest").run();
	}

	private static String reportOf(Outcome outcome) {
		Budget budget = new Budget(Limits.DEFAULT, Clock.systemUTC());
		return Report.write(outcome, budget, new Usage(List.of(), 0, 0), LocalDateTime.of(2027, 1, 1, 14, 30));
	}

	private static GapList gaps(String... classNames) {
		return new GapList(Arrays.stream(classNames).map(SampleProject::gap).toList());
	}

	private static Gap webGap(String className) {
		Gap gap = SampleProject.gap(className);
		return new Gap(gap.title(), gap.requirement(), gap.requirementQuote(), gap.expected(), "e2e", gap.topic(),
				className, gap.reason(), gap.sourceFiles(), gap.exampleTest());
	}

	private static WrittenTest writtenForWeb(String className) {
		return new WrittenTest(SampleProject.code(className).replace("unit.agent", "e2e.agent")
			.replace("class " + className, "class " + className + " extends BrowserTestBase"), "Sayfayı dener.");
	}

	private static WrittenTest written(String className) {
		return new WrittenTest(SampleProject.code(className), "Uzak günü dener.");
	}

	private static Diagnosis testError(String className) {
		return new Diagnosis(Cause.TEST, "Ad yanlış", "cannot find symbol", "", SampleProject.code(className),
				"Ad düzeltildi");
	}

	private static Diagnosis appError(String evidence) {
		return new Diagnosis(Cause.APP, "Rezervasyon kabul edildi", evidence, "Booking.java", "", "");
	}

	private static BugCheck confirmation(boolean confirmed) {
		return new BugCheck("Adımlar", confirmed, "Kod incelendi");
	}

	private static Diagnosis unclear() {
		return new Diagnosis(Cause.UNCLEAR, "Belli değil", "", "", "", "");
	}

	private class FakeModel implements Model {

		@Override
		public <T> T ask(String prompt, String schema, Class<T> answerType) {
			prompts.add(prompt);
			if (prompt.contains("yalnız **web arayüzü** incelenir")) {
				return answerType.cast(webGaps);
			}
			if (answerType == ExistingTest.class) {
				boolean tested = alreadyTested.stream().anyMatch(name -> prompt.contains("`" + name + "`"));
				return answerType.cast(new ExistingTest(tested, tested ? shownTest : "", "Aynı adımlar"));
			}
			Object answer = answers.remove();
			if (answer instanceof RuntimeException exception) {
				throw exception;
			}
			return answerType.cast(answer);
		}

	}

	private class FakeRunner implements TestRunner {

		@Override
		public Coverage measure(Duration longest) {
			return new Coverage(3, 4, List.of("Booking.java: satır 9"));
		}

		@Override
		public Result run(String fullClassName, Duration longest) {
			String path = "backend/src/test/java/" + fullClassName.replace('.', '/') + ".java";
			assertThat(Files.exists(project.root.resolve(path))).isTrue();
			return results.remove();
		}

	}

}
