package com.sahabul.agent;

import java.time.Duration;

/** Testleri derler ve çalıştırır. */
interface TestRunner {

	/** Projeyi derler ve testlerin bugüne kadar çalıştırdığı satırları ölçer. */
	Coverage measure(Duration longest);

	/** Tek bir test sınıfını derleyip çalıştırır. */
	Result run(String fullClassName, Duration longest);

	enum Status {
		PASSED, FAILED, NOT_COMPILED, REJECTED, TIMED_OUT
	}

	/**
	 * @param output hata mesajı veya derleme hatası
	 * @param logs backend'in uyarı ve hata logları
	 */
	record Result(Status status, String output, String logs) {

		boolean passed() {
			return status == Status.PASSED;
		}

	}

	/** Test çalıştırılamadı ve nedeni test değil: proje derlenmiyor, Docker kapalı veya web sayfaları eski. */
	class SetupException extends RuntimeException {

		SetupException(String message) {
			super(message);
		}

	}

}
