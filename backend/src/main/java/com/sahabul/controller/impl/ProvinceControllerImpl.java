package com.sahabul.controller.impl;

import com.sahabul.controller.interfaces.IProvinceController;
import com.sahabul.dto.business.ProvinceResponse;
import com.sahabul.service.interfaces.IProvinceService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProvinceControllerImpl implements IProvinceController {

	private final IProvinceService provinceService;

	@Override
	public List<ProvinceResponse> list() {
		return provinceService.list();
	}

}
