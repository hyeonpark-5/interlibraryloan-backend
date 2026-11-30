package com.hyeon.interlibraryloan.domain.loanrequest.vo;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 상호대차 요청 번호. 형식은 LR-신청일(yyyyMMdd)-일련번호(여섯 자리)이고, 일련번호는 날마다 1부터 센다.
 * 예) LR-20261129-000001
 * <p>
 * 이용자와 사서가 전화나 창구에서 부르는 번호라 DB id와 따로 둔다.
 */
public record RequestNo(String value) {

	public static final int MAX_SEQUENCE = 999_999;

	private static final Pattern FORMAT = Pattern.compile("^LR-(\\d{8})-(\\d{6})$");

	public RequestNo {
		Objects.requireNonNull(value, "value");
		Matcher matcher = FORMAT.matcher(value);
		if (!matcher.matches()) {
			throw new IllegalArgumentException("요청 번호 형식이 아닙니다: " + value);
		}
		try {
			LocalDate.parse(matcher.group(1), DateTimeFormatter.BASIC_ISO_DATE);
		} catch (DateTimeParseException e) {
			throw new IllegalArgumentException("요청 번호의 날짜가 올바르지 않습니다: " + value, e);
		}
		if (Integer.parseInt(matcher.group(2)) == 0) {
			throw new IllegalArgumentException("요청 번호의 일련번호는 1부터 시작합니다: " + value);
		}
	}

	/** 신청일과 그날의 일련번호로 만든다. */
	public static RequestNo of(LocalDate requestDate, int sequence) {
		Objects.requireNonNull(requestDate, "requestDate");
		if (sequence < 1 || sequence > MAX_SEQUENCE) {
			throw new IllegalArgumentException("일련번호는 1부터 " + MAX_SEQUENCE + "까지입니다: " + sequence);
		}
		return new RequestNo("LR-%s-%06d".formatted(requestDate.format(DateTimeFormatter.BASIC_ISO_DATE), sequence));
	}

	public LocalDate requestDate() {
		return LocalDate.parse(value.substring(3, 11), DateTimeFormatter.BASIC_ISO_DATE);
	}

	public int sequence() {
		return Integer.parseInt(value.substring(12));
	}

	@Override
	public String toString() {
		return value;
	}
}
