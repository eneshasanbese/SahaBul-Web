package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.dto.staff.AcceptAsPlayerRequest;
import com.sahabul.dto.staff.AcceptInvitationRequest;
import com.sahabul.dto.staff.InvitationStepResponse;
import com.sahabul.dto.staff.VerifyInvitationRequest;

/** Davet edilen kişinin kodu girmesi ve daveti kabul etmesi (FR-66, FR-67). */
public interface IInvitationService {

	/** Bu kadar yanlış denemeden sonra kod geçersizdir (FR-13). */
	int MAX_WRONG_ATTEMPTS = 5;

	/** Kodu denetler ve sıradaki adımı söyler; yer ayırmaz. */
	InvitationStepResponse verify(VerifyInvitationRequest request);

	/** Hesabı olmayan, kaydını tamamlamamış veya hesabı pasif olan kişiyi çalışan yapar ve oturumunu açar. */
	SessionResponse accept(AcceptInvitationRequest request);

	/** Giriş yapmış oyuncuyu çalışan yapar ve bütün oturumlarını kapatır. */
	void acceptAsPlayer(CurrentUser currentUser, AcceptAsPlayerRequest request);

}
