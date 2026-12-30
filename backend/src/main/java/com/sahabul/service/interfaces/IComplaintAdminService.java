package com.sahabul.service.interfaces;

import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.business.PendingCountResponse;
import com.sahabul.dto.complaint.ComplaintCardResponse;
import com.sahabul.dto.complaint.ComplaintDetailResponse;
import com.sahabul.dto.complaint.ComplaintStatus;
import com.sahabul.dto.complaint.ComplaintType;
import com.sahabul.dto.complaint.ContentRemovalResponse;

/** Yöneticinin şikâyet işlemleri (FR-62, FR-63). Sonuçlanmış şikâyet yeniden sonuçlandırılamaz. */
public interface IComplaintAdminService {

	/** Bekleyenler eskiden yeniye, sonuçlananlar yeniden eskiye. {@code type} null ise bütün türler gelir. */
	PageResponse<ComplaintCardResponse> list(ComplaintStatus status, ComplaintType type, PageQuery query);

	PendingCountResponse countPending();

	ComplaintDetailResponse detail(Long complaintId);

	/** Yalnız bu şikâyeti kapatır, içeriğe dokunmaz. */
	void reject(Long complaintId);

	/** İçeriği kaldırır ve bekleyen bütün şikâyetlerini kapatır; yorumda cevaplarınınkini de. */
	ContentRemovalResponse removeContent(Long complaintId);

}
