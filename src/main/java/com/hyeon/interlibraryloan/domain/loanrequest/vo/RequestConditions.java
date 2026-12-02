package com.hyeon.interlibraryloan.domain.loanrequest.vo;

import com.hyeon.interlibraryloan.domain.book.type.InterlibraryIneligibleReason;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;

/**
 * 신청 가능 여부를 판단하는 데 필요한 사실들. 신청 서비스가 DB에서 모아 채운다.
 * 판단은 {@link com.hyeon.interlibraryloan.domain.loanrequest.policy.LoanRequestEligibility}가 한다.
 *
 * @param patronStatus             이용자 상태
 * @param suspendedUntil           대출 정지 마지막 날. 정지가 아니면 null
 * @param overdueAtLendingLibrary  고른 자료의 도서관에서 빌린 책을 반납하지 않은 채 반납예정일이 지났는가.
 *                                 연체 제한은 연체 도서가 속한 도서관에만 걸린다
 * @param restrictedAtLendingLibrary 고른 자료의 도서관에서 이용 제한 기간인가.
 *                                 연체한 책을 반납한 뒤의 제한이 여기에 든다
 * @param restrictedForUnclaimed  도착한 책을 여러 번 찾아가지 않아 제한된 기간인가. 모든 도서관에 걸린다
 * @param activeRequestCount       이용자 기준 진행 중인 요청 수
 * @param maxActiveRequests        요청관 정책의 동시 진행 한도
 * @param sameBibInProgress        같은 서지를 이용자 기준 진행 중으로 신청해 두었는가
 * @param sameLibrary              이용자 소속 도서관과 자료 소장 도서관이 같은가
 * @param borrowingLibraryEnabled  요청관이 상호대차에 참여하는가
 * @param lendingLibraryEnabled    제공관이 상호대차에 참여하는가
 * @param itemIneligibleReasons    고른 자료를 내줄 수 없는 이유. 비어 있으면 배정 가능
 * @param today                    판단 기준일
 */
public record RequestConditions(
		PatronStatus patronStatus,
		LocalDate suspendedUntil,
		boolean overdueAtLendingLibrary,
		boolean restrictedAtLendingLibrary,
		boolean restrictedForUnclaimed,
		int activeRequestCount,
		int maxActiveRequests,
		boolean sameBibInProgress,
		boolean sameLibrary,
		boolean borrowingLibraryEnabled,
		boolean lendingLibraryEnabled,
		Set<InterlibraryIneligibleReason> itemIneligibleReasons,
		LocalDate today) {

	public RequestConditions {
		Objects.requireNonNull(patronStatus, "patronStatus");
		Objects.requireNonNull(today, "today");
		if (activeRequestCount < 0) {
			throw new IllegalArgumentException("activeRequestCount는 0 이상이어야 합니다");
		}
		if (maxActiveRequests <= 0) {
			throw new IllegalArgumentException("maxActiveRequests는 1 이상이어야 합니다");
		}
		itemIneligibleReasons = Set.copyOf(Objects.requireNonNull(itemIneligibleReasons, "itemIneligibleReasons"));
	}
}
