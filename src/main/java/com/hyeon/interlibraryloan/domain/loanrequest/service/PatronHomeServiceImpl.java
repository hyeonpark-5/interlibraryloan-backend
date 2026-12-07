package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryPolicyRepository;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.library.service.LibraryCalendarService;
import com.hyeon.interlibraryloan.domain.library.vo.LibraryDayInfo;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronHomeResponse;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.Loan;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.policy.RequestUrgency;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.type.PatronStage;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.ActiveRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.UrgentRequest;
import com.hyeon.interlibraryloan.domain.restriction.service.PatronRestrictionQueryService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link PatronHomeService} 구현.
 * <p>
 * 여기서는 읽어서 모으기만 한다. 무엇이 급한지는 {@link RequestUrgency}가,
 * 도서관이 오늘 여는지는 {@link LibraryCalendarService}가 정한다.
 * 진행 중인 요청은 한 번만 읽고, 건수와 연체, 급한 한 건을 모두 그 결과에서 낸다.
 * 쿼리 수는 요청 건수와 상관없이 고정이다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PatronHomeServiceImpl implements PatronHomeService {

	private final LibraryRepository libraryRepository;
	private final LibraryPolicyRepository libraryPolicyRepository;
	private final LoanRequestRepository loanRequestRepository;
	private final LoanRepository loanRepository;
	private final PatronRestrictionQueryService restrictionQueryService;
	private final LibraryCalendarService libraryCalendarService;
	private final Clock clock;

	@Override
	public PatronHomeResponse home(Actor actor) {
		Objects.requireNonNull(actor, "actor");
		if (actor.type() != ActorType.PATRON) {
			throw new ForbiddenException("이용자만 홈 화면을 볼 수 있습니다");
		}
		LocalDate today = LocalDate.now(clock);
		List<ActiveRequest> active = activeRequestsOf(actor.patronId());

		return new PatronHomeResponse(
				today,
				restrictionQueryService.activeRestrictions(actor.patronId(), today).stream()
						.map(restriction -> new PatronHomeResponse.Restriction(restriction.reason(),
								restriction.libraryName(), restriction.endsOn()))
						.toList(),
				RequestUrgency.overdue(active, today).stream()
						.map(request -> new PatronHomeResponse.OverdueLoan(request.loanRequestId(), request.title(),
								request.lendingLibraryName(), request.dueDate(),
								ChronoUnit.DAYS.between(request.dueDate(), today)))
						.toList(),
				requestLimit(actor.libraryId(), active.size()),
				stageCounts(active),
				RequestUrgency.mostUrgent(active, today).map(urgent -> mostUrgent(urgent, today)).orElse(null),
				libraryToday(actor.libraryId(), today));
	}

	/** 진행 중인 요청과 그 대출 기록을 한 번씩만 읽는다 */
	private List<ActiveRequest> activeRequestsOf(Long patronId) {
		List<LoanRequest> requests = loanRequestRepository.findWithBookByPatronIdAndStatusIn(patronId,
				LoanRequestStatus.patronActiveStatuses());
		Map<Long, Loan> loans = loanRepository.findAllById(requests.stream().map(LoanRequest::getId).toList())
				.stream()
				.collect(Collectors.toMap(Loan::getLoanRequestId, Function.identity()));
		return requests.stream()
				.map(request -> new ActiveRequest(
						request.getId(),
						request.getBibRecord().getTitle(),
						request.getLendingLibrary().getName(),
						request.getStatus(),
						request.getPickupDueDate(),
						loans.containsKey(request.getId()) ? loans.get(request.getId()).getDueDate() : null))
				.toList();
	}

	/** 한도는 요청관(이용자 소속 도서관) 정책을 따른다. 신청할 때 쓰는 기준과 같다 */
	private PatronHomeResponse.RequestLimit requestLimit(Long libraryId, int activeCount) {
		int limit = libraryPolicyRepository.findById(libraryId)
				.orElseThrow(() -> new IllegalStateException("도서관 정책이 없습니다: " + libraryId))
				.getMaxActiveRequests();
		return new PatronHomeResponse.RequestLimit(activeCount, limit, activeCount >= limit);
	}

	/** 진행 중인 단계마다 한 줄씩. 그 단계의 요청이 없어도 0건으로 넣는다 */
	private static List<PatronHomeResponse.StageCount> stageCounts(List<ActiveRequest> active) {
		Map<PatronStage, Long> counts = active.stream()
				.collect(Collectors.groupingBy(request -> PatronStage.of(request.status(), null),
						Collectors.counting()));
		Set<LoanRequestStatus> statuses = LoanRequestStatus.patronActiveStatuses();
		return statuses.stream()
				.map(status -> PatronStage.of(status, null))
				.distinct()
				.sorted(Comparator.naturalOrder())
				.map(stage -> new PatronHomeResponse.StageCount(stage.name(), stage.getLabel(),
						Math.toIntExact(counts.getOrDefault(stage, 0L))))
				.toList();
	}

	private static PatronHomeResponse.MostUrgent mostUrgent(UrgentRequest urgent, LocalDate today) {
		return new PatronHomeResponse.MostUrgent(
				urgent.request().loanRequestId(),
				urgent.request().title(),
				urgent.kind(),
				urgent.date(),
				urgent.date() == null ? null : ChronoUnit.DAYS.between(today, urgent.date()));
	}

	private PatronHomeResponse.LibraryToday libraryToday(Long libraryId, LocalDate today) {
		Library library = libraryRepository.findById(libraryId)
				.orElseThrow(() -> new IllegalStateException("도서관이 없습니다: " + libraryId));
		LibraryDayInfo day = libraryCalendarService.dayInfo(libraryId, today);
		return new PatronHomeResponse.LibraryToday(
				library.getName(),
				library.getPhone(),
				library.getRoadAddress(),
				library.getHomepageUrl(),
				day.open(),
				day.closureReason(),
				day.holidayName(),
				day.nextClosedDate(),
				day.regularClosures().stream()
						.map(rule -> new PatronHomeResponse.RegularClosure(rule.weekOfMonth(), rule.dayOfWeek()))
						.toList());
	}
}
