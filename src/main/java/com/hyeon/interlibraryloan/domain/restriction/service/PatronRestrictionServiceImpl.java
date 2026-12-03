package com.hyeon.interlibraryloan.domain.restriction.service;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.restriction.entity.PatronRestriction;
import com.hyeon.interlibraryloan.domain.restriction.repository.PatronRestrictionRepository;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import com.hyeon.interlibraryloan.global.config.RestrictionProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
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
	private final RestrictionProperties properties;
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

	@Override
	@Transactional(readOnly = true)
	public Instant unclaimedCountingSince(Long patronId) {
		Objects.requireNonNull(patronId, "patronId");
		Instant windowStart = ZonedDateTime.now(clock)
				.minusMonths(properties.unclaimed().windowMonths())
				.toInstant();
		// 제한 마지막 날의 다음 날 0시. 제한 기간에 생긴 미수령은 세지 않는다
		return restrictionRepository.findLastEndsOn(patronId, RestrictionReason.UNCLAIMED)
				.map(lastDay -> lastDay.plusDays(1).atStartOfDay(clock.getZone()).toInstant())
				.filter(restrictionEnded -> restrictionEnded.isAfter(windowStart))
				.orElse(windowStart);
	}

	@Override
	@Transactional
	public boolean restrictIfRepeatedlyUnclaimed(Patron patron, Long loanRequestId, long unclaimedCount) {
		if (unclaimedCount < properties.unclaimed().threshold()) {
			return false;
		}
		LocalDate today = LocalDate.now(clock);
		// 오늘이 첫날이므로 마지막 날은 제한 날수에서 하루를 뺀 만큼 뒤다
		restrictionRepository.save(PatronRestriction.unclaimed(patron, loanRequestId, today,
				today.plusDays(properties.unclaimed().blockDays() - 1L), clock.instant()));
		return true;
	}
}
