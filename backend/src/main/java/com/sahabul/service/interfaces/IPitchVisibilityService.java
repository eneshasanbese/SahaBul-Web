package com.sahabul.service.interfaces;

import com.sahabul.entity.Pitch;

/**
 * Sahanın oyunculara görünme koşulu: yayındadır, fiyatları tamdır, işletmesi onaylıdır ve sahibi askıda değildir.
 * Arama sorgusu ({@code PitchRepository.search}) aynı koşulu SQL'de uygular; biri değişirse diğeri de değişir.
 */
public interface IPitchVisibilityService {

	/** Sahanın işletmesi ve sahibi okunmuş olmalıdır. */
	boolean isVisible(Pitch pitch);

	/**
	 * Sahayı işletmesi, sahibi, ilçesi ve iliyle okur. Saha yoksa veya oyunculara görünmüyorsa {@code NOT_FOUND}
	 * hatası verir.
	 */
	Pitch requireVisible(Long pitchId);

}
