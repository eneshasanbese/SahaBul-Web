package com.sahabul.agent;

/** Yapay zekâ modeli. Ajanın testleri bunun yerine hazır cevap veren bir sahtesini kullanır. */
interface Model {

	/**
	 * Prompt'u gönderir, cevabı istenen türe çevirir.
	 * @param schema cevabın biçimi; resources/schemas/ içindeki dosyanın adı
	 */
	<T> T ask(String prompt, String schema, Class<T> answerType);

	/** Yapay zekâ cevap vermedi veya kullanılamayacak bir cevap verdi. */
	class ModelException extends RuntimeException {

		ModelException(String message) {
			super(message);
		}

	}

}
