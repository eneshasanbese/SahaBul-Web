package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IReportController;
import com.sahabul.dto.report.ReportQuery;
import com.sahabul.dto.report.ReportResponse;
import com.sahabul.service.interfaces.IReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ReportControllerImpl implements IReportController {

	private final IReportService reportService;

	@Override
	public ReportResponse report(CurrentUser currentUser, ReportQuery query) {
		return reportService.report(currentUser, query);
	}

}
