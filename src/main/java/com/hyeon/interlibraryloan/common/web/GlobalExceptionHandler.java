package com.hyeon.interlibraryloan.common.web;

import com.hyeon.interlibraryloan.common.exception.BusinessException;
import com.hyeon.interlibraryloan.common.exception.ErrorCode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * 모든 컨트롤러의 예외를 한 가지 오류 응답 형식(ProblemDetail)으로 바꾼다.
 * <ul>
 *   <li>{@link BusinessException}: 오류 코드가 정한 상태 코드로 응답한다.</li>
 *   <li>Spring이 던지는 요청 오류: 부모 클래스가 처리한다.
 *       JSON 형식 오류나 입력 검증 실패 같은 400이면 code를 INVALID_INPUT으로 채운다.
 *       없는 주소(404)처럼 그 밖의 것은 Spring 기본 응답 그대로라 code가 없다.</li>
 *   <li>그 밖의 예외: 프로그램 오류다. 로그에 남기고 500으로 응답한다. 내부 메시지는 응답에 싣지 않는다.</li>
 * </ul>
 * 응답에는 표준 항목(title, status, detail, instance)에 더해 오류 코드 이름인 code가 실린다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	static final String CODE = "code";
	static final String ERRORS = "errors";

	@ExceptionHandler(BusinessException.class)
	public ProblemDetail handleBusiness(BusinessException ex) {
		ProblemDetail problem = problemOf(ex.getErrorCode(), ex.getMessage());
		ex.getDetails().forEach(problem::setProperty);
		return problem;
	}

	@ExceptionHandler(Exception.class)
	public ProblemDetail handleUnexpected(Exception ex) {
		log.error("처리하지 못한 예외", ex);
		return problemOf(ErrorCode.INTERNAL_ERROR, "잠시 후 다시 시도해 주세요");
	}

	/** 입력 검증 실패. 어느 항목이 왜 틀렸는지 errors에 담는다 */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail problem = problemOf(ErrorCode.INVALID_INPUT, "입력 값을 확인해 주세요");
		List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
				.sorted(Comparator.comparing(FieldError::getField))
				.map(error -> Map.of("field", error.getField(), "message", String.valueOf(error.getDefaultMessage())))
				.toList();
		problem.setProperty(ERRORS, errors);
		return handleExceptionInternal(ex, problem, headers, status, request);
	}

	/** Spring이 만든 400 응답에도 code와 title을 맞춘다 */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
		if (response != null && response.getBody() instanceof ProblemDetail problem
				&& problem.getStatus() == HttpStatus.BAD_REQUEST.value()) {
			problem.setTitle(ErrorCode.INVALID_INPUT.getTitle());
			problem.setProperty(CODE, ErrorCode.INVALID_INPUT.name());
		}
		return response;
	}

	private static ProblemDetail problemOf(ErrorCode errorCode, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(errorCode.getStatus(), detail);
		problem.setTitle(errorCode.getTitle());
		problem.setProperty(CODE, errorCode.name());
		return problem;
	}
}
