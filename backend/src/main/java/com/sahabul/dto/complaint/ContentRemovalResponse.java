package com.sahabul.dto.complaint;

import java.util.List;

/** İçeriğin kaldırılmasıyla kapanan bütün şikâyetler, istekteki dahil. */
public record ContentRemovalResponse(List<Long> closedComplaintIds) {
}
