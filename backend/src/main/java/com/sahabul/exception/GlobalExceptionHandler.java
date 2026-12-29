package com.sahabul.exception;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/** Bütün hata cevaplarını tek biçimde (Problem Details, RFC 9457) üretir. */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handleApp(AppException exception) {
		return response(exception.getStatus(), exception.getCode(), exception.getFieldErrors(),
				exception.getProperties());
	}

	// Okunamayan ve geçersiz istek

	@ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
			MultipartException.class})
	ResponseEntity<ProblemDetail> handleUnreadableRequest(Exception exception) {
		return response(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
	}

	/** İstek gövdesindeki veya {@code PageQuery} gibi bir nesnedeki alanlar. */
	@ExceptionHandler
	ResponseEntity<ProblemDetail> handleInvalidObject(MethodArgumentNotValidException exception) {
		Map<String, String> messages = new LinkedHashMap<>();
		for (FieldError error : exception.getBindingResult().getFieldErrors()) {
			// Değer alanın türüne çevrilememiştir (page=abc); bu, alan hatası sayılmaz
			if (error.isBindingFailure()) {
				return response(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
			}
			addMessage(messages, error.getField(), error);
		}
		return validationFailed(messages);
	}

	/** Metot parametresinde doğrudan yazılan kurallar, ör. {@code @RequestParam @Max(5) int value}. */
	@ExceptionHandler
	ResponseEntity<ProblemDetail> handleInvalidParameter(HandlerMethodValidationException exception) {
		Map<String, String> messages = new LinkedHashMap<>();
		for (ParameterValidationResult result : exception.getParameterValidationResults()) {
			if (result instanceof ParameterErrors objectErrors) {
				for (FieldError error : objectErrors.getFieldErrors()) {
					addMessage(messages, error.getField(), error);
				}
			} else {
				for (MessageSourceResolvable error : result.getResolvableErrors()) {
					addMessage(messages, result.getMethodParameter().getParameterName(), error);
				}
			}
		}
		return validationFailed(messages);
	}

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handleTooLargeFile(MaxUploadSizeExceededException exception) {
		return response(HttpStatus.CONTENT_TOO_LARGE, ErrorCode.FILE_TOO_LARGE);
	}

	// Oturum ve yetki

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handleUnauthenticated(AuthenticationException exception) {
		return response(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED);
	}

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException exception) {
		return response(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED);
	}

	// Veritabanı ve diğer hatalar

	/** Yalnız benzersiz indeks ihlali çakışmadır; CHECK, FK ve boş değer ihlali beklenmeyen hatadır. */
	@ExceptionHandler
	ResponseEntity<ProblemDetail> handleDatabaseConstraint(DataIntegrityViolationException exception) {
		if (exception.getCause() instanceof ConstraintViolationException violation
				&& violation.getKind() == ConstraintKind.UNIQUE) {
			return response(HttpStatus.CONFLICT, ErrorCode.ofUniqueIndex(violation.getConstraintName()));
		}
		return handleUnexpected(exception);
	}

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handleOther(Exception exception) {
		// Spring'in kendi istek hataları HTTP kodunu taşır: 400, 405, 406, 415
		if (exception instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
			HttpStatus status = HttpStatus.valueOf(error.getStatusCode().value());
			return response(status, status == HttpStatus.NOT_FOUND ? ErrorCode.NOT_FOUND : ErrorCode.INVALID_REQUEST);
		}
		return handleUnexpected(exception);
	}

	private ResponseEntity<ProblemDetail> handleUnexpected(Exception exception) {
		log.error("Beklenmeyen hata", exception);
		return response(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR);
	}

	// Yardımcılar

	/** Alan başına tek mesaj kalır; boş alan mesajı, aynı alanın diğer mesajlarının yerine geçer. */
	private static void addMessage(Map<String, String> messages, String field, MessageSourceResolvable error) {
		if (isEmptyValueError(error)) {
			messages.put(field, error.getDefaultMessage());
		} else {
			messages.putIfAbsent(field, error.getDefaultMessage());
		}
	}

	private static boolean isEmptyValueError(MessageSourceResolvable error) {
		String[] codes = error.getCodes();
		if (codes == null || codes.length == 0) {
			return false;
		}
		// Son kod, bozulan kuralın anotasyon adıdır
		return List.of("NotBlank", "NotNull", "NotEmpty").contains(codes[codes.length - 1]);
	}

	private static ResponseEntity<ProblemDetail> validationFailed(Map<String, String> messages) {
		List<FieldErrorDetail> fieldErrors = new ArrayList<>();
		messages.forEach((field, message) -> fieldErrors.add(new FieldErrorDetail(field, message)));
		return response(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, fieldErrors, Map.of());
	}

	private static ResponseEntity<ProblemDetail> response(HttpStatus status, ErrorCode code) {
		return response(status, code, code.fieldErrors(), Map.of());
	}

	private static ResponseEntity<ProblemDetail> response(HttpStatus status, ErrorCode code,
			List<FieldErrorDetail> fieldErrors, Map<String, Object> properties) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(status, code.getDetail());
		body.setProperty("code", code.name());
		body.setProperty("fieldErrors", fieldErrors);
		properties.forEach(body::setProperty);
		return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
	}

}
