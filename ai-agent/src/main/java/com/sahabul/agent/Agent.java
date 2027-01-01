package com.sahabul.agent;

import com.sahabul.agent.Answers.BugCheck;
import com.sahabul.agent.Answers.Cause;
import com.sahabul.agent.Answers.Diagnosis;
import com.sahabul.agent.Answers.ExistingTest;
import com.sahabul.agent.Answers.GapList;
import com.sahabul.agent.Answers.WrittenTest;
import com.sahabul.agent.Outcome.AddedTest;
import com.sahabul.agent.Outcome.AppBug;
import com.sahabul.agent.Outcome.Fix;
import com.sahabul.agent.Outcome.RemovedTest;
import com.sahabul.agent.TestRunner.Result;
import com.sahabul.agent.TestRunner.Status;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Eksik testleri buldurur, yazdırır, çalıştırır; düşen testi bir kez düzelttirir. */
class Agent {

	private static final int BUG_CHECKS = 2;

	private final ProjectFiles project;

	private final AgentFiles files;

	private final CodeRules rules;

	private final Prompts prompts;

	private final Model model;

	private final TestRunner runner;

	private final Budget budget;

	private final String rejectedTests;

	private final Outcome outcome = new Outcome();

	Agent(ProjectFiles project, AgentFiles files, Prompts prompts, Model model, TestRunner runner, Budget budget,
			String rejectedTests) {
		this.project = project;
		this.files = files;
		this.rules = new CodeRules(project.requirements());
		this.prompts = prompts;
		this.model = model;
		this.runner = runner;
		this.budget = budget;
		this.rejectedTests = rejectedTests;
	}

	Outcome run() {
		try {
			log("Proje derleniyor ve ölçülüyor");
			outcome.before = runner.measure(budget.remaining());
			outcome.after = outcome.before;
			List<Gap> gaps = findGaps();
			log(gaps.size() + " eksik test bulundu");
			gaps.forEach(this::tryGap);
			if (!gaps.isEmpty() && outcome.added.isEmpty()) {
				outcome.stopReasons.add("Yazılan testlerin hiçbiri çalışmadı");
			}
			if (!outcome.added.isEmpty()) {
				measureAgain();
			}
		} catch (Budget.LimitReachedException limit) {
			outcome.notes.add(limit.getMessage() + "; ajan yeni teste başlamadı");
			if (outcome.added.isEmpty()) {
				outcome.stopReasons.add("Sınır dolana kadar çalışan bir test yazılamadı");
			}
		} catch (Model.ModelException | TestRunner.SetupException exception) {
			outcome.stopReasons.add(exception.getMessage());
		}
		return outcome;
	}

	/** Testler geçti; yalnız yeni yüzde ölçülemezse yayın durdurulmaz. */
	private void measureAgain() {
		try {
			outcome.after = runner.measure(budget.remaining());
		} catch (TestRunner.SetupException exception) {
			outcome.notes.add("Yeni JaCoCo yüzdesi ölçülemedi");
		}
	}

	/**
	 * Bütün kod tek istekte Gemini'nin dakikalık sınırını aşabilir; bu yüzden backend ve web ayrı sorulur.
	 * İki listeden sırayla birer eksik alınır, böylece biri sınırı tek başına doldurmaz.
	 */
	private List<Gap> findGaps() {
		log("Backend'in eksik testleri aranıyor");
		List<Gap> backend = askGaps("backend", project.backendCode(), List.of("unit", "integration"),
				outcome.before.list());
		log("Web arayüzünün eksik testleri aranıyor");
		List<Gap> web = askGaps("web arayüzü", project.webCode(), List.of("e2e"), "Web kodu ölçülmez.");

		List<Gap> gaps = new ArrayList<>();
		for (int i = 0; i < Math.max(backend.size(), web.size()); i++) {
			if (i < backend.size()) {
				gaps.add(backend.get(i));
			}
			if (i < web.size()) {
				gaps.add(web.get(i));
			}
		}
		// Sırayla bakılır: 5 yeni eksik bulununca kalanlar sorulmaz
		return gaps.stream().filter(gap -> !alreadyTested(gap)).limit(budget.limits().tests()).toList();
	}

	/**
	 * Eksik aranırken testlerin yalnız adları görülür; bu yüzden var olan bir davranış eksik sanılabilir. Test yazılmadan
	 * önce benzer testlerin koduna baktırılır. Gösterilen test projede yoksa cevaba uyulmaz.
	 */
	private boolean alreadyTested(Gap gap) {
		String similarTests = project.similarTests(gap);
		if (similarTests.isEmpty()) {
			return false;
		}
		ExistingTest existing = model.ask(prompts.fill("6-check-existing", Map.of(
				"className", gap.className(),
				"title", gap.title(),
				"requirement", gap.requirement(),
				"requirementQuote", gap.requirementQuote(),
				"expected", gap.expected(),
				"similarTests", similarTests)), "6-check-existing", ExistingTest.class);
		if (!existing.tested() || !project.hasTestClass(existing.className())) {
			return false;
		}
		remove(gap, "Zaten sınanıyor: `" + existing.className() + "`. " + existing.reason());
		return true;
	}

	private List<Gap> askGaps(String part, String code, List<String> types, String uncoveredLines) {
		String prompt = prompts.fill("1-find-gaps", Map.of(
				"part", part,
				"testTypes", String.join(", ", types),
				"maxTests", String.valueOf(budget.limits().tests()),
				"requirements", project.requirements(),
				"sourceCode", code,
				"existingTests", project.existingTests(),
				"uncoveredLines", uncoveredLines,
				"rejectedTests", rejectedTests.isBlank() ? "Yok." : rejectedTests));
		return model.ask(prompt, "1-find-gaps", GapList.class).gaps().stream()
			.filter(gap -> types.contains(gap.type()))
			.toList();
	}

	private void tryGap(Gap gap) {
		log(gap.requirement() + ": " + gap.title());
		List<String> problems = rules.checkGap(gap);
		if (problems.isEmpty() && project.hasTestClass(gap.className())) {
			problems = List.of("Bu adda bir test zaten var: " + gap.className());
		}
		if (!problems.isEmpty()) {
			remove(gap, String.join("; ", problems));
			return;
		}
		try {
			budget.checkTime();
			writeAndRun(gap);
		} catch (Budget.LimitReachedException | Model.ModelException | TestRunner.SetupException exception) {
			// Yarım kalan test projede bırakılmaz
			remove(gap, exception.getMessage());
			throw exception;
		}
	}

	private void writeAndRun(Gap gap) {
		WrittenTest written = model.ask(writePrompt(gap), "2-write-test", WrittenTest.class);
		String code = written.code();
		Result result = saveAndRun(gap, code);
		if (result.passed()) {
			add(new AddedTest(gap, written.explanation(), null));
			return;
		}

		Diagnosis diagnosis = examine(gap, code, result, true);
		if (diagnosis.cause() == Cause.TEST && !diagnosis.fixedCode().isBlank()) {
			List<String> problems = rules.checkFix(code, diagnosis.fixedCode());
			if (problems.isEmpty()) {
				log("  Test düzeltiliyor: " + diagnosis.fixSummary());
				Fix fix = new Fix(diagnosis.fixSummary(), changedChecks(code, diagnosis.fixedCode()),
						changedChecks(diagnosis.fixedCode(), code));
				code = diagnosis.fixedCode();
				result = saveAndRun(gap, code);
				if (result.passed()) {
					add(new AddedTest(gap, written.explanation(), fix));
					return;
				}
			}
			diagnosis = examine(gap, code, result, false);
		}

		if (!showsAppBug(diagnosis, result)) {
			remove(gap, diagnosis.explanation());
			return;
		}
		// Yayını durdurmadan önce test bir kez daha çalıştırılır; ara sıra düşen test hata sayılmaz
		Result second = saveAndRun(gap, code);
		if (second.passed()) {
			remove(gap, "Test ilk denemede düştü, aynı kodla ikinci denemede geçti; sonucu güvenilir değil");
			return;
		}
		// Yapay zekâ kendi testinin yanlışını uygulamaya yükleyebilir; iddia iki ayrı soruda da doğrulanmalıdır
		for (int i = 0; i < BUG_CHECKS; i++) {
			BugCheck check = confirmBug(gap, code, result, diagnosis);
			if (!check.confirmed()) {
				remove(gap, "Uygulama hatası sanıldı, kontrolde doğrulanmadı: " + check.reason());
				return;
			}
		}
		files.delete(gap.testPath());
		outcome.bugs.add(new AppBug(gap, diagnosis, result.output(), code));
		outcome.stopReasons.add("Uygulama gereksinime uymuyor: " + gap.requirement() + ", " + gap.title());
		log("  Uygulama hatası bulundu");
	}

	/** Kuralları çiğneyen kod dosyaya yazılmaz ve çalıştırılmaz. */
	private Result saveAndRun(Gap gap, String code) {
		List<String> problems = rules.checkCode(gap, code);
		if (!problems.isEmpty()) {
			return new Result(Status.REJECTED, "Kod kabul edilmedi:\n" + String.join("\n", problems), "");
		}
		budget.checkTime();
		files.save(gap.testPath(), code.strip() + "\n");
		Result result = runner.run(gap.fullClassName(), budget.remaining());
		if (result.status() == Status.TIMED_OUT) {
			budget.checkTime();
		}
		log("  " + result.status());
		return result;
	}

	/** "Uygulama hatalı" kararı yalnız test çalıştıysa ve gösterilen kanıt çıktıda varsa geçerlidir. */
	private static boolean showsAppBug(Diagnosis diagnosis, Result result) {
		String evidence = oneLine(diagnosis.evidence());
		return diagnosis.cause() == Cause.APP && result.status() == Status.FAILED && !evidence.isEmpty()
				&& oneLine(result.output() + "\n" + result.logs()).contains(evidence);
	}

	private String writePrompt(Gap gap) {
		return prompts.fill("2-write-test", Map.ofEntries(
				Map.entry("testPath", gap.testPath()),
				Map.entry("packageName", gap.packageName()),
				Map.entry("className", gap.className()),
				Map.entry("testRules", project.testRules(gap.type())),
				Map.entry("title", gap.title()),
				Map.entry("requirement", gap.requirement()),
				Map.entry("wholeRequirement", project.requirement(gap.requirement())),
				Map.entry("requirementQuote", gap.requirementQuote()),
				Map.entry("expected", gap.expected()),
				Map.entry("type", gap.type()),
				Map.entry("exampleTest", project.exampleTest(gap)),
				Map.entry("supportCode", project.supportCode()),
				Map.entry("dataClasses", project.dataClasses()),
				Map.entry("testIds", project.testIds()),
				Map.entry("sourceFiles", project.show(gap.sourceFiles()))));
	}

	private Diagnosis examine(Gap gap, String code, Result result, boolean canFix) {
		return model.ask(prompts.fill("3-examine-failure", Map.ofEntries(
				Map.entry("canFix", canFix ? "Evet, bir kez" : "Hayır"),
				Map.entry("title", gap.title()),
				Map.entry("requirement", gap.requirement()),
				Map.entry("wholeRequirement", project.requirement(gap.requirement())),
				Map.entry("requirementQuote", gap.requirementQuote()),
				Map.entry("expected", gap.expected()),
				Map.entry("testCode", code),
				Map.entry("testOutput", result.output()),
				Map.entry("logs", result.logs().isBlank() ? "Uyarı veya hata yok." : result.logs()),
				Map.entry("supportCode", project.supportCode()),
				Map.entry("dataClasses", project.dataClasses()),
				Map.entry("testIds", project.testIds()),
				Map.entry("sourceFiles", project.show(gap.sourceFiles())))), "3-examine-failure", Diagnosis.class);
	}

	private BugCheck confirmBug(Gap gap, String code, Result result, Diagnosis diagnosis) {
		return model.ask(prompts.fill("5-confirm-bug", Map.ofEntries(
				Map.entry("claim", diagnosis.explanation()),
				Map.entry("title", gap.title()),
				Map.entry("expected", gap.expected()),
				Map.entry("testCode", code),
				Map.entry("wholeRequirement", project.requirement(gap.requirement())),
				Map.entry("testOutput", result.output()),
				Map.entry("logs", result.logs().isBlank() ? "Uyarı veya hata yok." : result.logs()),
				Map.entry("supportCode", project.supportCode()),
				Map.entry("dataClasses", project.dataClasses()),
				Map.entry("sourceFiles", project.show(gap.sourceFiles())))), "5-confirm-bug", BugCheck.class);
	}

	/** İlk kodda olup ikincisinde olmayan kontrol satırları. */
	private static List<String> changedChecks(String code, String otherCode) {
		List<String> others = otherCode.lines().map(String::strip).toList();
		return code.lines()
			.map(String::strip)
			.filter(CodeRules::isCheck)
			.filter(line -> !others.contains(line))
			.toList();
	}

	private void add(AddedTest test) {
		outcome.added.add(test);
		log("  Eklendi: " + test.gap().className());
	}

	private void remove(Gap gap, String reason) {
		files.delete(gap.testPath());
		outcome.removed.add(new RemovedTest(gap, reason));
		log("  Eklenmedi: " + reason);
	}

	private static String oneLine(String text) {
		return text.replaceAll("\\s+", " ").strip();
	}

	private static void log(String message) {
		System.out.println(message);
	}

}
