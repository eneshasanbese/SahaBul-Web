package com.sahabul.exception;

import org.springframework.http.HttpStatus;

/** 403: kişinin bu işleme yetkisi yok. */
public class ForbiddenException extends AppException {

	public ForbiddenException(ErrorCode code) {
		super(HttpStatus.FORBIDDEN, code);
	}

}
