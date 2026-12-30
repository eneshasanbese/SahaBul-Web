package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.report.ReportQuery;
import com.sahabul.dto.report.ReportResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;

public interface IReportController {

	@GetMapping("/api/business/report")
	ReportResponse report(@AuthenticationPrincipal CurrentUser currentUser, @Valid ReportQuery query);

}
