package com.sahabul.service.interfaces;

import com.sahabul.dto.business.ProvinceResponse;
import java.util.List;

public interface IProvinceService {

	/** Bütün iller ve ilçeleri, Türk alfabesi sırasıyla. */
	List<ProvinceResponse> list();

}
