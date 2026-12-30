package com.sahabul.service.interfaces;

import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.user.UserSummaryResponse;

/** Yöneticinin kullanıcı işlemleri. Yönetici hesabı listelenmez ve değiştirilemez. */
public interface IUserAdminService {

	/** Ad soyadda ve e-postada arar; {@code search} boşsa hepsi gelir. */
	PageResponse<UserSummaryResponse> list(String search, PageQuery query);

	/** Hesabı askıya alır, oturumlarını kapatır; ilanları kapanır, bekleyen istekleri düşer. Yinelenebilir. */
	UserSummaryResponse suspend(Long userId);

	/** Askıyı kaldırır; kapanan oturum, ilan ve istekler geri gelmez. Yinelenebilir. */
	UserSummaryResponse reactivate(Long userId);

}
