package com.hyeon.interlibraryloan.domain.loanrequest.policy;

import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.UrgencyKind;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.ActiveRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.UrgentRequest;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 이용자의 진행 중인 요청 가운데 무엇이 급한지 정한다.
 * <p>
 * 급한 순서는 {@link UrgencyKind}에 정의된 순서다. 연체, 수령 대기, 취소 필요, 반납 순이다.
 * 같은 종류가 여럿이면 기한이 이른 것을, 기한까지 같거나 없으면 먼저 신청한 것을 고른다.
 * 발송 준비 중이거나 배송 중인 요청은 이용자가 할 일이 없어 급한 것으로 치지 않는다.
 * Spring과 DB에 의존하지 않는다.
 */
public final class RequestUrgency {

	private static final Comparator<ActiveRequest> FIRST_REQUESTED = Comparator.comparing(ActiveRequest::loanRequestId);

	private RequestUrgency() {
	}

	/** 가장 급한 요청 하나. 이용자가 챙길 것이 없으면 비어 있다. */
	public static Optional<UrgentRequest> mostUrgent(Collection<ActiveRequest> requests, LocalDate today) {
		Objects.requireNonNull(requests, "requests");
		Objects.requireNonNull(today, "today");
		return earliest(requests, UrgencyKind.OVERDUE, request -> request.isOverdueOn(today), ActiveRequest::dueDate)
				.or(() -> earliest(requests, UrgencyKind.PICKUP_DUE,
						request -> request.status() == LoanRequestStatus.ARRIVED, ActiveRequest::pickupDueDate))
				.or(() -> requests.stream()
						.filter(request -> request.status() == LoanRequestStatus.UNFULFILLABLE)
						.min(FIRST_REQUESTED)
						.map(request -> new UrgentRequest(request, UrgencyKind.CANCEL_REQUIRED, null)))
				.or(() -> earliest(requests, UrgencyKind.RETURN_DUE,
						request -> request.status() == LoanRequestStatus.ON_LOAN, ActiveRequest::dueDate));
	}

	/** 그날 연체 중인 요청 모두. 오래 밀린 것부터 */
	public static List<ActiveRequest> overdue(Collection<ActiveRequest> requests, LocalDate today) {
		Objects.requireNonNull(requests, "requests");
		Objects.requireNonNull(today, "today");
		return requests.stream()
				.filter(request -> request.isOverdueOn(today))
				.sorted(Comparator.comparing(ActiveRequest::dueDate).thenComparing(FIRST_REQUESTED))
				.toList();
	}

	private static Optional<UrgentRequest> earliest(Collection<ActiveRequest> requests, UrgencyKind kind,
			Predicate<ActiveRequest> matches, Function<ActiveRequest, LocalDate> dateOf) {
		return requests.stream()
				.filter(matches)
				.min(Comparator.comparing(dateOf).thenComparing(FIRST_REQUESTED))
				.map(request -> new UrgentRequest(request, kind, dateOf.apply(request)));
	}
}
