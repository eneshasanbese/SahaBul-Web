package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.staff.InvitationRequest;
import com.sahabul.dto.staff.StaffResponse;

/** Sahibin çalışan ve davet işlemleri (FR-13, FR-14). Bütün metotlar işletmenin güncel kadrosunu döndürür. */
public interface IStaffService {

	StaffResponse get(CurrentUser currentUser);

	/** Daveti kaydeder ve kodları gönderir. Hiçbir kod gönderilemezse davet silinir, {@code INVITATION_NOT_SENT} döner. */
	StaffResponse invite(CurrentUser currentUser, InvitationRequest request);

	/** Kabul edebilecek durumdaki kişiye yeni kod gönderir; eski kodu geçersiz olur, davetin bitişi değişmez. */
	StaffResponse resend(CurrentUser currentUser, Long recipientId);

	/** Kişinin henüz kabul edilmemiş davetini iptal eder; aranan sayı değişmez. */
	StaffResponse cancel(CurrentUser currentUser, Long recipientId);

	/** Çalışanı çıkarır ve oturumlarını kapatır. Önceden oyuncu olan hesap oyuncuya döner, diğeri pasif olur. */
	StaffResponse remove(CurrentUser currentUser, Long employeeId);

}
