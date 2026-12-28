package com.sahabul.controller.impl;

import com.sahabul.controller.interfaces.IHealthController;
import com.sahabul.dto.HealthResponse;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthControllerImpl implements IHealthController {

	@Override
	public HealthResponse health() {
		return new HealthResponse("UP");
	}

}
