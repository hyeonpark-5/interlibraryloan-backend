package com.hyeon.interlibraryloan.domain.loanrequest.vo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RequestNoTest {

	private static final LocalDate DAY = LocalDate.of(2026, 11, 29);

	@Test
	@DisplayName("신청일과 일련번호로 LR-날짜-여섯자리 번호를 만든다")
	void format() {
		assertThat(RequestNo.of(DAY, 1).value()).isEqualTo("LR-20261129-000001");
		assertThat(RequestNo.of(DAY, 999_999).value()).isEqualTo("LR-20261129-999999");
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(ints = {0, -1, 1_000_000})
	@DisplayName("일련번호는 1부터 999999까지다")
	void sequenceRange(int sequence) {
		assertThatThrownBy(() -> RequestNo.of(DAY, sequence)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("번호에서 신청일과 일련번호를 다시 읽을 수 있다")
	void readBack() {
		RequestNo no = new RequestNo("LR-20261129-000042");

		assertThat(no.requestDate()).isEqualTo(DAY);
		assertThat(no.sequence()).isEqualTo(42);
		assertThat(no).isEqualTo(RequestNo.of(DAY, 42));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {
			"LR-2026112-000001",
			"LR-20261129-00001",
			"lr-20261129-000001",
			"LR-20261129000001",
			"LR-TEST-0001",
			"LR-20261399-000001",
			"LR-20261129-000000",
			" LR-20261129-000001",
	})
	@DisplayName("형식이 틀리거나 없는 날짜이거나 일련번호가 0이면 요청 번호가 아니다")
	void invalid(String value) {
		assertThatThrownBy(() -> new RequestNo(value)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("만든 번호는 요청 번호 컬럼 길이 20자 안에 들어간다")
	void fitsColumn() {
		assertThat(RequestNo.of(DAY, 999_999).value()).hasSizeLessThanOrEqualTo(20);
	}
}
