package com.sahabul.controller.interfaces;

import com.sahabul.dto.business.ProvinceResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;

public interface IProvinceController {

	@GetMapping("/api/provinces")
	List<ProvinceResponse> list();

}
