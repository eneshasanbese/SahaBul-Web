package com.sahabul.dto.business;

import java.util.List;

public record ProvinceResponse(Long id, String name, List<DistrictResponse> districts) {
}
