package com.sahabul.exception;

import org.springframework.http.HttpStatus;

/** 400: service'in bulduğu alan hataları; alanlar {@link #withField} ile eklenir. */
public class InvalidInputException extends AppException {

	public InvalidInputException() {
		super(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED);
	}

}
