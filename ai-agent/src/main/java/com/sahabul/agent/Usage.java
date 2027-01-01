package com.sahabul.agent;

import java.util.ArrayList;
import java.util.List;

/**
 * Yapay zekânın bir çalışmada ne kadar kullanıldığı.
 * @param models cevap veren modeller, kullanılma sırasıyla
 * @param tokens istek ve cevapların toplamı
 * @param largestRequest en büyük tek isteğin token sayısı
 */
record Usage(List<String> models, int tokens, int largestRequest) {

	/** Google'ın ücretsiz kullanımda bir dakikada kabul ettiği token. Tek istek bundan büyük olmamalıdır. */
	static final int TOKENS_PER_MINUTE = 250_000;

	private static final int WARNING_LEVEL = 200_000;

	/** Yayını durdurmayan ama raporda görülmesi gereken durumlar. */
	List<String> notes() {
		List<String> notes = new ArrayList<>();
		if (models.contains(Gemini.BACKUP_MODEL)) {
			notes.add("Ana model cevap vermediği için yedek modele geçildi: " + Gemini.BACKUP_MODEL);
		}
		if (largestRequest > WARNING_LEVEL) {
			notes.add("Dikkat: En büyük istek " + largestRequest + " token. Tek istek dakikalık sınırı ("
					+ TOKENS_PER_MINUTE + ") aşarsa ajan çalışamaz; gönderilen kod küçültülmeli");
		}
		return notes;
	}

}
