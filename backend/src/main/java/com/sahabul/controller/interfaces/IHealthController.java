package com.sahabul.controller.interfaces;

import com.sahabul.dto.HealthResponse;
import org.springframework.web.bind.annotation.GetMapping;

public interface IHealthController {

	@GetMapping("/api/health")
	HealthResponse health();

}
