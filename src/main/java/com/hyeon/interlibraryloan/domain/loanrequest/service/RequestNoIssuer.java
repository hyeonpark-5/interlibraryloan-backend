package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestNo;
import java.time.LocalDate;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 요청 번호 발급. 날짜별 카운터를 한 문장으로 올리고 그 값을 받는다.
 * <p>
 * 신청 트랜잭션 안에서 부르면 카운터 행의 잠금이 신청이 끝날 때까지 이어진다.
 * 그래서 같은 날 신청은 번호를 받는 순간 차례로 줄을 서지만, 신청이 실패해 되돌려지면 번호도 함께 되돌려져
 * 번호에 빈 곳이 생기지 않는다. 이 규모에서는 빈 곳 없는 번호 쪽이 낫다고 보고 이렇게 둔다.
 */
@Component
@RequiredArgsConstructor
public class RequestNoIssuer {

	private static final String NEXT_SEQUENCE_SQL = """
			insert into loan_request_no_counter (request_date, last_no)
			values (?, 1)
			on conflict (request_date) do update set last_no = loan_request_no_counter.last_no + 1
			returning last_no
			""";

	private final JdbcTemplate jdbcTemplate;

	/** 신청일의 다음 요청 번호. 하루 한도를 넘으면 DB CHECK 제약이 막는다. */
	@Transactional
	public RequestNo issue(LocalDate requestDate) {
		Objects.requireNonNull(requestDate, "requestDate");
		Integer sequence = jdbcTemplate.queryForObject(NEXT_SEQUENCE_SQL, Integer.class, requestDate);
		return RequestNo.of(requestDate, Objects.requireNonNull(sequence, "sequence"));
	}
}
