package com.sahabul.agent;

import java.util.List;

/** Yapay zekânın prompt'lara verdiği cevaplar; biçimleri resources/schemas/ klasöründedir. */
final class Answers {

	private Answers() {
	}

	record GapList(List<Gap> gaps) {
	}

	/** Önerilen davranışı zaten sınayan bir test var mı? */
	record ExistingTest(boolean tested, String className, String reason) {
	}

	record WrittenTest(String code, String explanation) {
	}

	enum Cause {
		TEST, APP, UNCLEAR
	}

	record Diagnosis(Cause cause, String explanation, String evidence, String likelyPlace, String fixedCode,
			String fixSummary) {
	}

	/** "Uygulama hatalı" iddiasını çürütmeye çalışan ayrı sorunun cevabı. */
	record BugCheck(String steps, boolean confirmed, String reason) {
	}

	record Comments(String summary, List<TestComment> tests, List<Problem> problems, List<String> remainingGaps) {
	}

	record TestComment(String className, String why) {
	}

	record Problem(String title, String whatHappened, String likelyCause, String suggestion) {
	}

}
