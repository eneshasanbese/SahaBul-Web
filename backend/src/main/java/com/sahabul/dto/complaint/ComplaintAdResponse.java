package com.sahabul.dto.complaint;

import com.sahabul.dto.ad.AdCardResponse;

/** Şikâyet edilen ilan. */
public record ComplaintAdResponse(String ownerName, String note, AdCardResponse card) {
}
