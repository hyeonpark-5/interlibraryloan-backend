package com.hyeon.interlibraryloan.domain.restriction.service;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.restriction.entity.PatronRestriction;
import com.hyeon.interlibraryloan.domain.restriction.repository.PatronRestrictionRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link PatronRestrictionService} 구현.
 */
@Service
@RequiredArgsConstructor
public class PatronRestrictionServiceImpl implements PatronRestrictionService {

	private final PatronRestrictionRepository restrictionRepository;
	private final Clock clock;

	@Override
	@Transactional
	public int restrictForOverdueReturn(Patron patron, Library lendingLibrary, Long loanRequestId,
			LocalDate dueDate, LocalDate returnedOn) {
		Objects.requireNonNull(dueDate, "dueDate");
		Objects.requireNonNull(returnedOn, "returnedOn");
		int overdueDays = Math.toIntExact(ChronoUnit.DAYS.between(dueDate, returnedOn));
		if (overdueDays <= 0) {
			return 0;
		}
		// 반납한 날이 첫날이므로 마지막 날은 연체 날수에서 하루를 뺀 만큼 뒤다
		restrictionRepository.save(PatronRestriction.overdue(patron, lendingLibrary, loanRequestId, returnedOn,
				returnedOn.plusDays(overdueDays - 1L), clock.instant()));
		return overdueDays;
	}
}
