package com.sahabul.dto.staff;

import java.util.List;

/** İşletmenin süren çalışanları, işe giriş sırasıyla, ve davetleri, yeniden eskiye. */
public record StaffResponse(List<EmployeeResponse> employees, List<InvitationResponse> invitations) {
}
