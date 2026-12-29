package com.sahabul.service.impl;

import com.sahabul.dto.business.DistrictResponse;
import com.sahabul.dto.business.ProvinceResponse;
import com.sahabul.entity.District;
import com.sahabul.entity.Province;
import com.sahabul.repository.DistrictRepository;
import com.sahabul.service.interfaces.IProvinceService;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProvinceServiceImpl implements IProvinceService {

	private final DistrictRepository districtRepository;

	@Override
	@Transactional(readOnly = true)
	public List<ProvinceResponse> list() {
		List<ProvinceResponse> provinces = new ArrayList<>();
		for (District district : districtRepository.findAllWithProvince()) {
			Province province = district.getProvince();
			// İlçeler ile göre sıralı gelir; il değişince listeye yeni il eklenir
			if (provinces.isEmpty() || !provinces.getLast().id().equals(province.getId())) {
				provinces.add(new ProvinceResponse(province.getId(), province.getName(), new ArrayList<>()));
			}
			provinces.getLast().districts().add(new DistrictResponse(district.getId(), district.getName()));
		}
		return provinces;
	}

}
