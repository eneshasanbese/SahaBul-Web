package com.sahabul.exception;

import org.springframework.http.HttpStatus;

/** 422: iş kuralı engeli, ör. iptal süresi geçti. */
public class BusinessRuleException extends AppException {

	public BusinessRuleException(ErrorCode code) {
		super(HttpStatus.UNPROCESSABLE_CONTENT, code);
	}

}
