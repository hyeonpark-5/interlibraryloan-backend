package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.entity.LibraryPolicy;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryPolicyRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.domain.loanrequest.vo.RequestConditions;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.restriction.service.PatronRestrictionQueryService;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 사전 차단에 필요한 사실을 DB에서 모은다. 판단은 하지 않는다.
 * <p>
 * 신청할 때와, 신청하기 전에 화면에서 신청할 수 있는지 보여줄 때 같은 사실을 쓰도록 한 곳에 둔다.
 * 진행 중 한도는 요청관(이용자 소속 도서관) 정책을, 신간 제한은 제공관(자료 소장 도서관) 정책을 따른다.
 * 호출하는 쪽의 트랜잭션 안에서 읽는다.
 */
@Component
@RequiredArgsConstructor
public class RequestConditionsReader {

	private final LibraryPolicyRepository libraryPolicyRepository;
	private final LoanRequestRepository loanRequestRepository;
	private final LoanRepository loanRepository;
	private final PatronRestrictionQueryService restrictionQueryService;

	/** 이용자가 이 자료를 신청할 때의 사실 */
	public RequestConditions read(Patron patron, Item item, LocalDate today) {
		return read(patron, List.of(item), today).get(item.getId());
	}

	/**
	 * 이용자가 이 자료들 각각을 신청할 때의 사실. 자료 id별로 돌려준다.
	 * 이용자에 대한 사실은 한 번만 읽고, 도서관과 서지에 대한 사실은 도서관마다, 서지마다 한 번씩만 읽는다.
	 */
	public Map<Long, RequestConditions> read(Patron patron, Collection<Item> items, LocalDate today) {
		Objects.requireNonNull(patron, "patron");
		Objects.requireNonNull(today, "today");
		Library borrowing = patron.getLibrary();
		Set<LoanRequestStatus> active = LoanRequestStatus.patronActiveStatuses();
		int activeCount = Math.toIntExact(loanRequestRepository.countByPatronIdAndStatusIn(patron.getId(), active));
		int maxActive = policyOf(borrowing).getMaxActiveRequests();
		boolean restrictedForUnclaimed = restrictionQueryService.isRestrictedForUnclaimed(patron.getId(), today);

		Map<Long, Integer> newBookBlockDays = new HashMap<>();
		Map<Long, Boolean> overdue = new HashMap<>();
		Map<Long, Boolean> restricted = new HashMap<>();
		Map<Long, Boolean> sameBibInProgress = new HashMap<>();
		Map<Long, RequestConditions> conditions = new LinkedHashMap<>();
		for (Item item : items) {
			Library lending = item.getLibrary();
			Long bibRecordId = item.getBibRecord().getId();
			conditions.put(item.getId(), new RequestConditions(
					patron.getStatus(),
					patron.getSuspendedUntil(),
					overdue.computeIfAbsent(lending.getId(), libraryId ->
							loanRepository.existsOverdueAtLendingLibrary(patron.getId(), libraryId, today)),
					restricted.computeIfAbsent(lending.getId(), libraryId ->
							restrictionQueryService.isRestrictedAt(patron.getId(), libraryId, today)),
					restrictedForUnclaimed,
					activeCount,
					maxActive,
					sameBibInProgress.computeIfAbsent(bibRecordId, id ->
							loanRequestRepository.existsByPatronIdAndBibRecordIdAndStatusIn(patron.getId(), id, active)),
					Objects.equals(borrowing.getId(), lending.getId()),
					borrowing.isInterlibraryEnabled(),
					lending.isInterlibraryEnabled(),
					item.interlibraryIneligibleReasons(
							newBookBlockDays.computeIfAbsent(lending.getId(),
									libraryId -> policyOf(lending).getNewBookBlockDays()),
							today),
					today));
		}
		return conditions;
	}

	private LibraryPolicy policyOf(Library library) {
		return libraryPolicyRepository.findById(library.getId())
				.orElseThrow(() -> new IllegalStateException("도서관 정책이 없습니다: " + library.getCode()));
	}
}
