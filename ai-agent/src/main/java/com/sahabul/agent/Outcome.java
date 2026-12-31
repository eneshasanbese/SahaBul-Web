package com.sahabul.agent;

import java.util.ArrayList;
import java.util.List;

/** Bir çalışmanın sonuçları; rapor bunlardan yazılır. */
class Outcome {

	final List<AddedTest> added = new ArrayList<>();

	final List<RemovedTest> removed = new ArrayList<>();

	final List<AppBug> bugs = new ArrayList<>();

	/** Yayını durduran nedenler; boşsa aşama geçer. */
	final List<String> stopReasons = new ArrayList<>();

	/** Yayını durdurmayan ama raporda yazması gereken durumlar. */
	final List<String> notes = new ArrayList<>();

	Coverage before = Coverage.NONE;

	Coverage after = Coverage.NONE;

	Answers.Comments comments;

	boolean passed() {
		return stopReasons.isEmpty();
	}

	/** @param fix yapılan düzeltme; düzeltme gerekmediyse null */
	record AddedTest(Gap gap, String explanation, Fix fix) {
	}

	/** @param oldChecks düzeltmede değişen kontrollerin eski hâli */
	record Fix(String summary, List<String> oldChecks, List<String> newChecks) {
	}

	record RemovedTest(Gap gap, String reason) {
	}

	record AppBug(Gap gap, Answers.Diagnosis diagnosis, String output, String code) {
	}

}
