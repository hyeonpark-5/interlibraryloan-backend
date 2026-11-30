package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.book.dto.response.BookDetail;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.service.ItemRequestabilityChecker;
import com.hyeon.interlibraryloan.domain.loanrequest.policy.LoanRequestEligibility;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestConditions;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link ItemRequestabilityChecker} 구현. 책 검색 화면에 신청할 수 있는지를 알려준다.
 * <p>
 * 신청 서비스와 같은 사실({@link RequestConditionsReader})을 같은 규칙({@link LoanRequestEligibility})으로 판단한다.
 * 여기서 신청할 수 있다고 나온 자료는 그 사이에 상태가 바뀌지 않는 한 실제로 신청된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ItemRequestabilityCheckerImpl implements ItemRequestabilityChecker {

	private final PatronRepository patronRepository;
	private final RequestConditionsReader conditionsReader;
	private final Clock clock;

	@Override
	public Map<Long, List<BookDetail.BlockReason>> blockReasons(Actor actor, Collection<Item> items) {
		Objects.requireNonNull(actor, "actor");
		Objects.requireNonNull(items, "items");
		if (actor.type() != ActorType.PATRON) {
			throw new ForbiddenException("이용자만 신청할 수 있는 자료를 볼 수 있습니다");
		}
		Patron patron = patronRepository.findById(actor.patronId())
				.orElseThrow(() -> new NotFoundException(ErrorCode.PATRON_NOT_FOUND,
						"이용자가 없습니다: " + actor.patronId()));
		Map<Long, RequestConditions> conditions = conditionsReader.read(patron, items, LocalDate.now(clock));

		Map<Long, List<BookDetail.BlockReason>> reasons = new LinkedHashMap<>();
		conditions.forEach((itemId, condition) -> reasons.put(itemId,
				LoanRequestEligibility.evaluate(condition).stream()
						.sorted()
						.map(reason -> new BookDetail.BlockReason(reason.name(), reason.getDescription()))
						.toList()));
		return reasons;
	}
}
