package com.sahabul.dto.business;

import com.sahabul.enums.BusinessStatus;

/** Sahibin kendi işletmesi veya başvurusu. */
public record BusinessResponse(BusinessStatus status, String name, String phone, Long provinceId, String provinceName,
		Long districtId, String districtName, String address, String taxNumber, String rejectionReason) {
}
