package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.restriction.service.PatronRestrictionQueryService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 이용자가 지금 상호대차 책을 받을 수 없는지 본다.
 * <p>
 * 대출 처리와, 사서 화면에 받을 수 있는 사람을 보여줄 때 같은 조건을 쓰도록 한 곳에 둔다.
 * 신청을 막는 이용 제한과 같은 조건이다. 신청자 본인에게도, 대신 받는 가족에게도 똑같이 쓴다.
 * 호출하는 쪽의 트랜잭션 안에서 읽는다.
 */
@Component
@RequiredArgsConstructor
public class ReceivingRestrictionChecker {

	private final PatronRestrictionQueryService restrictionQueryService;
	private final LoanRepository loanRepository;

	/**
	 * 미수령 제한 중이거나, 그 도서관에서 이용 제한 중이거나, 그 도서관의 책을 연체하고 아직 반납하지 않았으면 받을 수 없다.
	 *
	 * @param lendingLibraryId 받으려는 책을 가진 도서관
	 */
	public boolean isRestricted(Long patronId, Long lendingLibraryId, LocalDate today) {
		return restrictionQueryService.isRestrictedFromReceiving(patronId, lendingLibraryId, today)
				|| loanRepository.existsOverdueAtLendingLibrary(patronId, lendingLibraryId, today);
	}
}
