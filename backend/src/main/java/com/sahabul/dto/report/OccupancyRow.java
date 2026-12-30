package com.sahabul.dto.report;

import java.util.List;

/** Bir saatin pazartesiden pazara doluluk yüzdeleri; o gün ve saatte hiç açık saat yoksa {@code null}. */
public record OccupancyRow(int hour, List<Integer> percents) {
}
