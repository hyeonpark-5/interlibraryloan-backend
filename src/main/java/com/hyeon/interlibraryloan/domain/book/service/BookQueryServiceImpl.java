package com.hyeon.interlibraryloan.domain.book.service;

import com.hyeon.interlibraryloan.domain.book.dto.response.BookDetail;
import com.hyeon.interlibraryloan.domain.book.dto.response.BookSummary;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.library.entity.LibraryPolicy;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryPolicyRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.LikeKeyword;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link BookQueryService} 구현.
 * <p>
 * 검색은 DB의 LIKE로 한다. 세 글자 이상 이어진 말이 있는 검색어는 트라이그램 인덱스로 찾고,
 * 그보다 짧은 검색어는 전체를 읽는다. 짧은 검색어는 책이 많아질수록 느려진다.
 * <p>
 * 쿼리 수는 건수와 상관없이 고정한다. 한 쪽의 책을 읽고, 그 책들의 자료를 도서관과 함께 한 번에 읽고,
 * 그 도서관들의 정책을 한 번에 읽는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookQueryServiceImpl implements BookQueryService {

	/** 더는 도서관에 없는 자료. 이용자에게 보여주지 않는다 */
	private static final Set<ItemStatus> GONE = EnumSet.of(ItemStatus.WITHDRAWN, ItemStatus.LOST);

	/** 트라이그램 인덱스가 쓰는 조각의 길이 */
	private static final int TRIGRAM_LENGTH = 3;

	private final BibRecordRepository bibRecordRepository;
	private final ItemRepository itemRepository;
	private final LibraryPolicyRepository libraryPolicyRepository;
	private final ItemRequestabilityChecker requestabilityChecker;
	private final Clock clock;

	@Override
	public Page<BookSummary> search(String keyword, int page, int size) {
		String trimmed = keyword == null ? "" : keyword.strip();
		if (trimmed.length() < MIN_KEYWORD_LENGTH) {
			throw new InvalidInputException("검색어는 " + MIN_KEYWORD_LENGTH + "글자 이상이어야 합니다");
		}
		String pattern = "%" + LikeKeyword.escape(trimmed.toLowerCase(Locale.ROOT)) + "%";
		PageRequest pageable = PageRequest.of(page, size, Sort.by("title", "id"));
		Page<BibRecord> books = hasTrigram(trimmed)
				? bibRecordRepository.searchByTrigram(pattern, pageable)
				: bibRecordRepository.searchByFullScan(pattern, pageable);

		List<Long> bibIds = books.getContent().stream().map(BibRecord::getId).toList();
		Map<Long, List<Item>> itemsByBib = presentItems(bibIds).stream()
				.collect(Collectors.groupingBy(item -> item.getBibRecord().getId()));
		Map<Long, Integer> newBookBlockDays = newBookBlockDaysByLibrary(
				itemsByBib.values().stream().flatMap(List::stream).toList());
		LocalDate today = LocalDate.now(clock);

		return books.map(book -> {
			List<Item> items = itemsByBib.getOrDefault(book.getId(), List.of());
			long libraries = items.stream().map(item -> item.getLibrary().getId()).distinct().count();
			long requestable = items.stream()
					.filter(item -> item.isInterlibraryEligible(newBookBlockDays.get(item.getLibrary().getId()), today))
					.count();
			return new BookSummary(book.getId(), book.getTitle(), book.getVolume(), book.getVolumeTitle(),
					book.getAuthor(), book.getPublisher(), book.getPublishedYear(), (int) libraries, (int) requestable);
		});
	}

	@Override
	public BookDetail detail(Long bibRecordId, Actor actor) {
		Objects.requireNonNull(bibRecordId, "bibRecordId");
		Objects.requireNonNull(actor, "actor");
		BibRecord book = bibRecordRepository.findById(bibRecordId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.BOOK_NOT_FOUND, "책이 없습니다: " + bibRecordId));
		List<Item> items = presentItems(List.of(bibRecordId));
		Map<Long, List<BookDetail.BlockReason>> blockReasons = requestabilityChecker.blockReasons(actor, items);

		List<BookDetail.Holding> holdings = items.stream()
				.map(item -> {
					List<BookDetail.BlockReason> reasons = blockReasons.getOrDefault(item.getId(), List.of());
					return new BookDetail.Holding(item.getId(), item.getLibrary().getId(), item.getLibrary().getName(),
							item.getCallNumber(), item.getShelfLocation(), item.getAccessoryNote(), reasons.isEmpty(),
							reasons);
				})
				.sorted(Comparator.comparing((BookDetail.Holding holding) -> !holding.requestable())
						.thenComparing(BookDetail.Holding::libraryName)
						.thenComparing(BookDetail.Holding::itemId))
				.toList();
		return new BookDetail(book.getId(), book.getIsbn13(), book.getTitle(), book.getVolume(),
				book.getVolumeTitle(), book.getAuthor(), book.getPublisher(), book.getPublishedYear(), book.getKdc(),
				holdings);
	}

	/**
	 * 검색어에 글자나 숫자가 {@value #TRIGRAM_LENGTH}자 이상 이어진 곳이 있는지.
	 * 있어야 트라이그램 인덱스가 후보를 걸러낼 수 있다.
	 */
	private static boolean hasTrigram(String keyword) {
		int run = 0;
		for (int codePoint : keyword.codePoints().toArray()) {
			run = Character.isLetterOrDigit(codePoint) ? run + 1 : 0;
			if (run >= TRIGRAM_LENGTH) {
				return true;
			}
		}
		return false;
	}

	/** 그 책들의 자료 가운데 도서관에 아직 있는 것 */
	private List<Item> presentItems(Collection<Long> bibRecordIds) {
		if (bibRecordIds.isEmpty()) {
			return List.of();
		}
		return itemRepository.findWithLibraryByBibRecordIdIn(bibRecordIds).stream()
				.filter(item -> !GONE.contains(item.getStatus()))
				.toList();
	}

	/** 자료를 가진 도서관마다의 신간 제한 일수 */
	private Map<Long, Integer> newBookBlockDaysByLibrary(Collection<Item> items) {
		Set<Long> libraryIds = items.stream().map(item -> item.getLibrary().getId()).collect(Collectors.toSet());
		return libraryPolicyRepository.findAllById(libraryIds).stream()
				.collect(Collectors.toMap(LibraryPolicy::getLibraryId, LibraryPolicy::getNewBookBlockDays));
	}
}
