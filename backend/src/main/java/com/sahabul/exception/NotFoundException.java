package com.sahabul.exception;

import org.springframework.http.HttpStatus;

/** 404: kayıt yok veya kişi onu göremez. */
public class NotFoundException extends AppException {

	public NotFoundException(ErrorCode code) {
		super(HttpStatus.NOT_FOUND, code);
	}

}
