package com.hyeon.interlibraryloan.domain.loanrequest.dto.response;

import com.hyeon.interlibraryloan.domain.library.type.ClosureReason;
import com.hyeon.interlibraryloan.domain.loanrequest.type.UrgencyKind;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

/**
 * 이용자 홈 화면에 필요한 것을 한 번에 모은 응답.
 * 날짜를 견주거나 건수를 세는 일은 모두 여기서 끝낸다. 화면은 받은 값을 보여주기만 한다.
 *
 * @param today        판단에 쓴 오늘 날짜
 * @param restrictions 지금 걸려 있는 이용 제한. 먼저 풀리는 것부터
 * @param overdueLoans 반납하지 않은 연체. 오래 밀린 것부터. 이 책의 도서관에는 지금 신청할 수 없다
 * @param stageCounts  진행 중인 단계별 건수. 0건인 단계도 빠지지 않는다
 * @param mostUrgent   가장 먼저 챙겨야 하는 요청. 챙길 것이 없으면 null
 * @param library      소속 도서관. 신청한 책을 받는 곳이다
 */
public record PatronHomeResponse(LocalDate today, List<Restriction> restrictions, List<OverdueLoan> overdueLoans,
		RequestLimit requestLimit, List<StageCount> stageCounts, MostUrgent mostUrgent, LibraryToday library) {

	/**
	 * @param libraryName 제한이 걸린 도서관. 모든 도서관에 걸린 제한이면 null
	 * @param endsOn      제한 마지막 날. 이날까지 막힌다
	 */
	public record Restriction(RestrictionReason reason, String libraryName, LocalDate endsOn) {
	}

	/** @param overdueDays 반납예정일에서 며칠 지났는가. 1 이상 */
	public record OverdueLoan(Long loanRequestId, String title, String lendingLibraryName, LocalDate dueDate,
			long overdueDays) {
	}

	/**
	 * @param activeCount 지금 진행 중인 건수
	 * @param activeLimit 동시에 진행할 수 있는 한도. 소속 도서관 정책을 따른다
	 * @param reached     한도가 찼는가. 차면 더 신청할 수 없다
	 */
	public record RequestLimit(int activeCount, int activeLimit, boolean reached) {
	}

	/**
	 * @param stage 화면이 분기에 쓰는 단계 코드
	 * @param label 그대로 보여줄 수 있는 문구
	 */
	public record StageCount(String stage, String label, int count) {
	}

	/**
	 * @param date     기준이 되는 기한. 연체와 반납은 반납예정일, 수령은 수령 기한이다. 취소 필요는 null
	 * @param daysLeft 기한까지 남은 날수. 0이면 오늘까지이고 음수면 지났다. 기한이 없으면 null
	 */
	public record MostUrgent(Long loanRequestId, String title, UrgencyKind kind, LocalDate date, Long daysLeft) {
	}

	/**
	 * @param closedReason    오늘 쉬는 이유. 여는 날이면 null
	 * @param holidayName     오늘이 공휴일이면 그 이름. 아니면 null
	 * @param nextClosedDate  오늘 뒤 처음 쉬는 날. 한 해 안에 없으면 null
	 * @param regularClosures 정기 휴관 규칙
	 */
	public record LibraryToday(String name, String phone, String roadAddress, String homepageUrl, boolean openToday,
			ClosureReason closedReason, String holidayName, LocalDate nextClosedDate,
			List<RegularClosure> regularClosures) {
	}

	/** @param weekOfMonth 그 달에 몇 번째로 오는 요일인가. 1부터 5까지 */
	public record RegularClosure(int weekOfMonth, DayOfWeek dayOfWeek) {
	}
}
