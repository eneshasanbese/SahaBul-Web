package com.sahabul.exception;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Projenin hata sınıflarının atası; cevaba yazılacak bilgileri taşır. */
@Getter
public abstract class AppException extends RuntimeException {

	private final HttpStatus status;

	private final ErrorCode code;

	private final List<FieldErrorDetail> fieldErrors = new ArrayList<>();

	private final Map<String, Object> properties = new LinkedHashMap<>();

	protected AppException(HttpStatus status, ErrorCode code) {
		super(code.name());
		this.status = status;
		this.code = code;
	}

	/** Hatayı formdaki bir alana bağlar. */
	public AppException withField(String field, String message) {
		fieldErrors.add(new FieldErrorDetail(field, message));
		return this;
	}

	/** Cevaba, en üst düzeyde, verilen adla bir alan ekler. */
	public AppException with(String name, Object value) {
		properties.put(name, value);
		return this;
	}

}
