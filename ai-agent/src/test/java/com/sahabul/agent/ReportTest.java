package com.sahabul.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.agent.Outcome.AddedTest;
import com.sahabul.agent.Outcome.Fix;
import com.sahabul.agent.Outcome.RemovedTest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ReportTest {

	private static final LocalDateTime TIME = LocalDateTime.of(2027, 1, 1, 14, 30);

	private final Budget budget = new Budget(Limits.DEFAULT, Clock.systemUTC());

	@Test
	@DisplayName("Raporun adında çalışmanın tarihi ve saati vardır")
	void namesFileByTime() {
		assertThat(Report.fileName(TIME)).isEqualTo("rapor-2027-01-01-1430.md");
	}

	@Test
	@DisplayName("Rapor eklenen testi, düzeltmeyi ve eklenmeyen testin nedenini yazar")
	void writesResults() {
		Outcome outcome = new Outcome();
		Fix fix = new Fix("Ad düzeltildi", List.of("assertThat(a).isEqualTo(1);"),
				List.of("assertThat(a).isEqualTo(2);"));
		outcome.added.add(new AddedTest(SampleProject.gap("FarDayTest"), "Uzak günü dener.", fix));
		outcome.removed.add(new RemovedTest(SampleProject.gap("OtherTest"), "Derlenmedi"));

		String report = Report.write(outcome, budget, new Usage(List.of("gemini-a"), 120, 90), TIME);

		assertThat(report).contains("Geçti, yayın yapılabilir", "unit/agent/booking/FarDayTest.java", "Ad düzeltildi",
				"önce: `assertThat(a).isEqualTo(1);`", "sonra: `assertThat(a).isEqualTo(2);`", "OtherTest",
				"Derlenmedi");
	}

}
