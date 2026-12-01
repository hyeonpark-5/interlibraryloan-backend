package com.hyeon.interlibraryloan.domain.book.service;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.HoldingImportProgress;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.policy.HoldingImportRule;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.HoldingImportProgressRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.book.type.HoldingSkipReason;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportResult;
import com.hyeon.interlibraryloan.domain.book.vo.ImportedHolding;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingPage;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingRecord;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 받아온 소장 자료 한 쪽을 DB에 넣는다. 한 쪽이 한 트랜잭션이다.
 * <p>
 * 자료를 넣는 것과 "이 쪽까지 받았다"는 기록을 고치는 것이 함께 확정된다.
 * 그래서 중간에 멈춰도 넣었는데 기록은 안 된 쪽이나, 기록은 됐는데 넣지 못한 쪽이 생기지 않는다.
 * 바깥을 부르는 일은 이 트랜잭션 밖에서 한다. 응답을 기다리는 동안 DB 연결을 붙잡지 않기 위해서다.
 * <p>
 * 쿼리 수는 쪽의 건수와 상관없이 고정한다. 이미 있는 자료와 서지를 한 번씩 읽어 가려낸다.
 */
@Component
@RequiredArgsConstructor
public class HoldingPageWriter {

	private final BibRecordRepository bibRecordRepository;
	private final ItemRepository itemRepository;
	private final MaterialTypeRepository materialTypeRepository;
	private final HoldingImportProgressRepository progressRepository;

	/**
	 * @param fetched        이 쪽에서 받아온 자료 수
	 * @param insertedBooks  새로 넣은 서지 수
	 * @param insertedItems  새로 넣은 자료 수
	 * @param alreadyPresent 이미 들어 있거나 같은 쪽에서 겹쳐서 넣지 않은 자료 수
	 * @param skipped        규칙에 따라 건너뛴 자료 수. 이유별
	 */
	public record Outcome(int fetched, int insertedBooks, int insertedItems, int alreadyPresent,
			Map<HoldingSkipReason, Integer> skipped) {
	}

	/**
	 * 한 쪽을 넣고 진행 기록을 고친다.
	 *
	 * @param pageNo 이 쪽의 번호. 진행 기록의 다음 쪽과 같아야 한다
	 */
	@Transactional
	public Outcome write(Library library, String keyword, int pageSize, int pageNo, HoldingPage page) {
		Map<HoldingSkipReason, Integer> skipped = new EnumMap<>(HoldingSkipReason.class);
		int alreadyPresent = 0;

		// 다듬는다. 다른 도서관의 자료가 섞여 왔으면 건너뛴다. 같은 쪽에서 고유키나 등록번호가 겹치면 처음 것만 남긴다
		Map<Long, ImportedHolding> byKey = new LinkedHashMap<>();
		Set<String> barcodes = new HashSet<>();
		for (HoldingRecord record : page.records()) {
			HoldingImportResult result = HoldingImportRule.convert(record);
			if (result.isSkipped()) {
				skipped.merge(result.skipReason(), 1, Integer::sum);
				continue;
			}
			ImportedHolding holding = result.holding();
			if (!holding.libraryCode().equals(library.getCode())) {
				skipped.merge(HoldingSkipReason.OTHER_LIBRARY, 1, Integer::sum);
				continue;
			}
			if (byKey.containsKey(holding.sourceBookKey()) || !barcodes.add(holding.barcode())) {
				alreadyPresent++;
				continue;
			}
			byKey.put(holding.sourceBookKey(), holding);
		}

		// 이미 들어 있는 자료를 가려낸다. 고유키가 같거나, 이 도서관에 같은 등록번호가 있으면 넣지 않는다
		List<ImportedHolding> fresh = new ArrayList<>();
		if (!byKey.isEmpty()) {
			Set<Long> existingKeys = itemRepository.findExistingSourceBookKeys(library.getId(), byKey.keySet());
			Set<String> existingBarcodes = itemRepository.findExistingBarcodes(library.getId(), barcodes);
			for (ImportedHolding holding : byKey.values()) {
				if (existingKeys.contains(holding.sourceBookKey()) || existingBarcodes.contains(holding.barcode())) {
					alreadyPresent++;
				} else {
					fresh.add(holding);
				}
			}
		}

		int insertedBooks = 0;
		if (!fresh.isEmpty()) {
			// 서지는 ISBN으로 묶는다. 이미 있으면 그 서지를 쓰고, 없으면 처음 나온 자료의 값으로 만든다
			Set<String> isbns = fresh.stream().map(holding -> holding.isbn().value()).collect(Collectors.toSet());
			Map<String, BibRecord> books = new HashMap<>(bibRecordRepository.findByIsbn13In(isbns).stream()
					.collect(Collectors.toMap(BibRecord::getIsbn13, Function.identity())));
			List<BibRecord> newBooks = new ArrayList<>();
			for (ImportedHolding holding : fresh) {
				if (!books.containsKey(holding.isbn().value())) {
					BibRecord book = bookOf(holding);
					books.put(book.getIsbn13(), book);
					newBooks.add(book);
				}
			}
			bibRecordRepository.saveAll(newBooks);
			insertedBooks = newBooks.size();

			Map<String, MaterialType> materialTypes = materialTypeRepository.findAll().stream()
					.collect(Collectors.toMap(MaterialType::getCode, Function.identity()));
			itemRepository.saveAll(fresh.stream()
					.map(holding -> itemOf(holding, library, books.get(holding.isbn().value()),
							materialTypes.get(holding.materialTypeCode())))
					.toList());
		}

		HoldingImportProgress progress = progressRepository.findByLibraryIdAndKeyword(library.getId(), keyword)
				.orElseGet(() -> progressRepository.save(HoldingImportProgress.start(library, keyword, pageSize)));
		progress.recordPage(pageSize, pageNo, page.totalCount(), page.hasNext(pageNo, pageSize));

		return new Outcome(page.records().size(), insertedBooks, fresh.size(), alreadyPresent, skipped);
	}

	private static BibRecord bookOf(ImportedHolding holding) {
		return BibRecord.builder()
				.isbn(holding.isbn())
				.title(holding.title())
				.volume(holding.volume())
				.volumeTitle(holding.volumeTitle())
				.author(holding.author())
				.publisher(holding.publisher())
				.publishedYear(holding.publishedYear())
				.kdc(holding.kdc())
				.build();
	}

	/** 바깥은 대출 상태와 입수일을 알려주지 않는다. 대출 가능하고 상호대차가 허용된 것으로 넣는다 */
	private static Item itemOf(ImportedHolding holding, Library library, BibRecord book, MaterialType materialType) {
		return Item.builder()
				.library(library)
				.bibRecord(book)
				.sourceBookKey(holding.sourceBookKey())
				.barcode(holding.barcode())
				.callNumber(holding.callNumber())
				.shelfLocation(holding.shelfLocation())
				.materialType(materialType)
				.status(ItemStatus.AVAILABLE)
				.interlibraryLendable(true)
				.accessoryNote(holding.accessoryNote())
				.build();
	}
}
