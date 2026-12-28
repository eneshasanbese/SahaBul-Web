package com.sahabul.exception;

import org.springframework.http.HttpStatus;

/** 401: oturum yok veya kapanmış. */
public class UnauthorizedException extends AppException {

	public UnauthorizedException(ErrorCode code) {
		super(HttpStatus.UNAUTHORIZED, code);
	}

}
