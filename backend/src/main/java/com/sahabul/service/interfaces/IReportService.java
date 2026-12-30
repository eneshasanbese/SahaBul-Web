package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.report.ReportQuery;
import com.sahabul.dto.report.ReportResponse;

public interface IReportService {

	/** Sahibin seçtiği aralık ve sahanın doluluğu ve geliri (FR-59, FR-60). */
	ReportResponse report(CurrentUser currentUser, ReportQuery query);

}
