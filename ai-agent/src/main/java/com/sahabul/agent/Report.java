package com.sahabul.agent;

import com.sahabul.agent.Answers.Comments;
import com.sahabul.agent.Outcome.AddedTest;
import com.sahabul.agent.Outcome.AppBug;
import com.sahabul.agent.Outcome.Fix;
import com.sahabul.agent.Outcome.RemovedTest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Çalışmanın raporu. Sayıları ve sonuçları program yazar; yapay zekâdan yalnız yorumlar alınır. */
class Report {

	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm");

	private static final DateTimeFormatter TITLE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

	private final StringBuilder text = new StringBuilder();

	private final Outcome outcome;

	private Report(Outcome outcome) {
		this.outcome = outcome;
	}

	static String fileName(LocalDateTime time) {
		return "rapor-" + FILE_TIME.format(time) + ".md";
	}

	static String write(Outcome outcome, Budget budget, Usage usage, LocalDateTime time) {
		Report report = new Report(outcome);
		report.line("# AI Agent raporu: " + TITLE_TIME.format(time)).line("");
		report.result(budget, usage);
		report.addedTests();
		report.removedTests();
		report.bugs();
		report.comments();
		return report.text.toString().stripTrailing() + "\n";
	}

	/** Yapay zekâya yorumlaması için verilen kısa sonuç listesi. */
	static String results(Outcome outcome) {
		Report report = new Report(outcome);
		report.addedTests();
		report.removedTests();
		report.bugs();
		return report.text.toString();
	}

	private void result(Budget budget, Usage usage) {
		line("**Sonuç:** " + (outcome.passed() ? "Geçti, yayın yapılabilir" : "Düştü, yayın yapılmaz")).line("");
		outcome.stopReasons.forEach(reason -> line("- " + reason.strip()));
		outcome.notes.forEach(note -> line("- " + note));
		if (!outcome.stopReasons.isEmpty() || !outcome.notes.isEmpty()) {
			line("");
		}
		if (outcome.comments != null) {
			line(outcome.comments.summary()).line("");
		}
		line("| Bilgi | Değer |").line("|---|---|");
		line("| Eklenen test | " + outcome.added.size() + " (sınır " + budget.limits().tests() + ") |");
		line("| Eklenmeyen test | " + outcome.removed.size() + " |");
		line("| Bulunan uygulama hatası | " + outcome.bugs.size() + " |");
		line("| JaCoCo: çalışan satır | " + outcome.before.percent() + " → " + outcome.after.percent() + " |");
		line("| Gemini'ye istek | " + budget.requests() + " (sınır " + budget.limits().requests() + ") |");
		line("| Kullanılan model | " + (usage.models().isEmpty() ? "Yok" : String.join(", ", usage.models())) + " |");
		line("| Kullanılan token | " + usage.tokens() + " |");
		line("| En büyük istek | " + usage.largestRequest() + " token (dakikalık sınır " + Usage.TOKENS_PER_MINUTE
				+ ") |");
		line("| Süre | " + budget.elapsed().toMinutes() + " dk " + budget.elapsed().toSecondsPart() + " sn (sınır "
				+ budget.limits().time().toMinutes() + " dk) |").line("");
	}

	private void addedTests() {
		line("## Eklenen testler").line("");
		if (outcome.added.isEmpty()) {
			line("Yok.").line("");
		}
		for (AddedTest test : outcome.added) {
			Gap gap = test.gap();
			heading(gap);
			line("- **Dosya:** `" + gap.testPath() + "`");
			line("- **Gereksinim:** " + gap.requirement() + ": \"" + gap.requirementQuote() + "\"");
			line("- **Beklenen sonuç:** " + gap.expected());
			line("- **Neden eksikti:** " + gap.reason());
			why(gap.className());
			line("- **Test ne yapıyor:** " + test.explanation());
			line("- **Düzeltme:** " + (test.fix() == null ? "Gerekmedi" : test.fix().summary()));
			if (test.fix() != null) {
				changedChecks(test.fix());
			}
			line("");
		}
	}

	/** Beklenen sonuç düzeltirken değişmişse okuyan kişi burada görür. */
	private void changedChecks(Fix fix) {
		if (fix.oldChecks().isEmpty() && fix.newChecks().isEmpty()) {
			return;
		}
		line("- **Dikkat, düzeltmede değişen kontroller:**");
		fix.oldChecks().forEach(check -> line("  - önce: `" + check + "`"));
		fix.newChecks().forEach(check -> line("  - sonra: `" + check + "`"));
	}

	private void why(String className) {
		if (outcome.comments == null) {
			return;
		}
		outcome.comments.tests().stream()
			.filter(comment -> comment.className().equals(className))
			.findFirst()
			.ifPresent(comment -> line("- **Neden gerekli:** " + comment.why()));
	}

	private void removedTests() {
		line("## Eklenmeyen testler").line("");
		if (outcome.removed.isEmpty()) {
			line("Yok.").line("");
		}
		for (RemovedTest test : outcome.removed) {
			line("- **" + test.gap().requirement() + ", " + test.gap().title() + "** (`" + test.gap().className()
					+ "`): " + test.reason().strip());
		}
		if (!outcome.removed.isEmpty()) {
			line("");
		}
	}

	private void bugs() {
		line("## Bulunan uygulama hataları").line("");
		if (outcome.bugs.isEmpty()) {
			line("Yok.").line("");
		}
		for (AppBug bug : outcome.bugs) {
			heading(bug.gap());
			line("- **Gereksinim:** " + bug.gap().requirement() + ": \"" + bug.gap().requirementQuote() + "\"");
			line("- **Beklenen sonuç:** " + bug.gap().expected());
			line("- **Olan:** " + bug.diagnosis().explanation());
			line("- **Olabileceği yer:** " + bug.diagnosis().likelyPlace()).line("");
			line("Testin çıktısı:").line("");
			code("text", bug.output().lines().limit(15).toList());
			line("Hatayı gösteren test (projeye eklenmedi):").line("");
			code("java", bug.code().lines().toList());
		}
	}

	private void comments() {
		Comments comments = outcome.comments;
		if (comments == null) {
			return;
		}
		if (!comments.problems().isEmpty()) {
			line("## Yapay zekânın yorumu").line("");
			comments.problems().forEach(problem -> line("- **" + problem.title() + ":** " + problem.whatHappened()
					+ " Olası neden: " + problem.likelyCause() + " Öneri: " + problem.suggestion()));
			line("");
		}
		if (!comments.remainingGaps().isEmpty()) {
			line("## Sonra yazılabilecek testler").line("");
			comments.remainingGaps().forEach(gap -> line("- " + gap));
			line("");
		}
	}

	private void heading(Gap gap) {
		line("### " + gap.requirement() + ": " + gap.title()).line("");
	}

	private void code(String language, List<String> lines) {
		line("```" + language);
		lines.forEach(this::line);
		line("```").line("");
	}

	private Report line(String line) {
		text.append(line).append('\n');
		return this;
	}

}
