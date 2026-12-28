package com.sahabul.exception;

import org.springframework.http.HttpStatus;

/** 409: başka bir kayıtla çakışma, ör. saat doldu. */
public class ConflictException extends AppException {

	public ConflictException(ErrorCode code) {
		super(HttpStatus.CONFLICT, code);
	}

}
