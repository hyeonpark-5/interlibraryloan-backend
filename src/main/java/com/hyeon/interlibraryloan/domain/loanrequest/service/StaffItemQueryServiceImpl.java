package com.hyeon.interlibraryloan.domain.loanrequest.service;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.service.BookQueryService;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffItemSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffItemSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.common.LikeKeyword;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link StaffItemQueryService} 구현.
 * <p>
 * 자료를 서지, 도서관과 함께 한 쿼리로 읽고, 그 자료들에 걸린 진행 중인 요청을 한 번에 읽는다.
 * 자료 하나에 진행 중인 요청은 하나뿐이다 (BR-04).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffItemQueryServiceImpl implements StaffItemQueryService {

	/** 자료 기준 진행 중. 끝나지 않은 모든 상태다 */
	private static final Set<LoanRequestStatus> ITEM_ACTIVE = Arrays.stream(LoanRequestStatus.values())
			.filter(LoanRequestStatus::isItemActive)
			.collect(Collectors.toUnmodifiableSet());

	private final ItemRepository itemRepository;
	private final LoanRequestRepository loanRequestRepository;

	@Override
	public Page<StaffItemSummary> search(StaffItemSearch search, int page, int size, Actor actor) {
		Objects.requireNonNull(search, "search");
		Objects.requireNonNull(actor, "actor");
		if (actor.type() != ActorType.LIBRARIAN) {
			throw new ForbiddenException("사서만 자료를 찾을 수 있습니다");
		}
		Pageable pageable = PageRequest.of(page, size);
		Page<Item> items = search.hasBarcode()
				? findByBarcode(search.barcode().strip(), pageable)
				: findByKeyword(search.keyword(), actor.libraryId(), pageable);

		List<Long> itemIds = items.getContent().stream().map(Item::getId).toList();
		Map<Long, LoanRequest> activeRequests = itemIds.isEmpty() ? Map.of()
				: loanRequestRepository.findByItemIdInAndStatusIn(itemIds, ITEM_ACTIVE).stream()
						.collect(Collectors.toMap(request -> request.getItem().getId(), Function.identity()));
		return items.map(item -> summary(item, activeRequests.get(item.getId())));
	}

	/** 등록번호가 같은 자료는 도서관마다 하나씩이라 많아야 도서관 수만큼이다. 쪽으로 나누지 않고 첫 쪽에 모두 담는다 */
	private Page<Item> findByBarcode(String barcode, Pageable pageable) {
		List<Item> found = itemRepository.findWithBookAndLibraryByBarcode(barcode);
		return new PageImpl<>(pageable.getPageNumber() == 0 ? found : List.of(), pageable, found.size());
	}

	private Page<Item> findByKeyword(String keyword, Long libraryId, Pageable pageable) {
		String trimmed = keyword == null ? "" : keyword.strip();
		if (trimmed.isEmpty()) {
			throw new InvalidInputException("등록번호(barcode)나 검색어(keyword) 중 하나는 있어야 합니다");
		}
		if (trimmed.length() < BookQueryService.MIN_KEYWORD_LENGTH) {
			throw new InvalidInputException("검색어는 " + BookQueryService.MIN_KEYWORD_LENGTH + "글자 이상이어야 합니다");
		}
		return itemRepository.searchInLibrary(libraryId, LikeKeyword.escape(trimmed), pageable);
	}

	private static StaffItemSummary summary(Item item, LoanRequest activeRequest) {
		BibRecord bib = item.getBibRecord();
		return new StaffItemSummary(item.getId(), item.getBarcode(), item.getLibrary().getId(),
				item.getLibrary().getName(), bib.getTitle(), bib.getVolume(), bib.getAuthor(), item.getCallNumber(),
				item.getShelfLocation(), item.getAccessoryNote(), item.getStatus(),
				activeRequest == null ? null : new StaffItemSummary.ActiveRequest(activeRequest.getId(),
						activeRequest.getRequestNo(), activeRequest.getStatus()));
	}
}
