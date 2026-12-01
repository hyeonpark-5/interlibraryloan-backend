package com.hyeon.interlibraryloan.domain.book.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.HoldingImportProgress;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException.Reason;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.HoldingImportProgressRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.book.type.HoldingSkipReason;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportPlan;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportSummary;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportSummary.StopReason;
import com.hyeon.interlibraryloan.domain.book.vo.Isbn;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingRecord;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;

/**
 * 소장 자료 받아오기. 실제 바깥은 부르지 않고 가짜 바깥 시스템을 끼워, 실제 DB에 넣어 확인한다.
 * <p>
 * 검색어는 "가" 하나만 쓴다. 도서관이 22곳이라 한 바퀴는 22번 호출이고, 코드 순서로 강남(MA), 강동(MB)이 맨 앞이다.
 * 자료를 넣어 두지 않은 도서관은 빈 쪽이 와서 한 번 부르면 끝난다.
 */
@SpringBootTest
@Transactional
@Import({TestcontainersConfiguration.class, HoldingImportServiceTest.FakeSourceConfiguration.class})
class HoldingImportServiceTest {

	static final String KEYWORD = "가";
	static final int LIBRARIES = 22;

	@TestConfiguration
	static class FakeSourceConfiguration {

		/** 실제 구현 대신 주입되도록 우선순위를 준다 */
		@Bean
		@Primary
		FakeHoldingSource fakeHoldingSource() {
			return new FakeHoldingSource();
		}
	}

	@Autowired
	HoldingImportService service;

	@Autowired
	FakeHoldingSource source;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	BibRecordRepository bibRecordRepository;

	@Autowired
	ItemRepository itemRepository;

	@Autowired
	MaterialTypeRepository materialTypeRepository;

	@Autowired
	HoldingImportProgressRepository progressRepository;

	@Autowired
	EntityManager entityManager;

	Library gangnam;
	Library gangdong;

	@BeforeEach
	void setUp() {
		source.reset();
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		gangdong = libraryRepository.findByCode("MB").orElseThrow();
	}

	/** 지어낸 ISBN. 앞 12자리에 맞는 검증 숫자를 찾아 붙인다 */
	private static String isbn(int no) {
		String first12 = "979119998" + String.format("%03d", no);
		for (int digit = 0; digit <= 9; digit++) {
			if (Isbn.tryParse(first12 + digit).isPresent()) {
				return first12 + digit;
			}
		}
		throw new IllegalStateException(first12);
	}

	/** 그 도서관의 자료 한 권. 고유키와 등록번호는 번호로 만든다 */
	private static HoldingRecord record(String libraryCode, int no, String isbn) {
		return new HoldingRecord(9_000_000_000L + no, libraryCode, "E" + libraryCode + String.format("%09d", no),
				"813.7-합" + no, "[시험]4층 종합자료실", "합성 도서 " + no, null, null, "합성 저자", "합성 출판사", "2020",
				isbn, false);
	}

	private static HoldingRecord record(String libraryCode, int no) {
		return record(libraryCode, no, isbn(no));
	}

	private HoldingImportSummary run(int pageSize, int maxCalls) {
		HoldingImportSummary summary = service.run(new HoldingImportPlan(List.of(KEYWORD), pageSize, maxCalls));
		entityManager.flush();
		entityManager.clear();
		return summary;
	}

	private HoldingImportProgress progressOf(Library library) {
		return progressRepository.findByLibraryIdAndKeyword(library.getId(), KEYWORD).orElseThrow();
	}

	@Nested
	@DisplayName("넣기")
	class Inserting {

		@Test
		@DisplayName("받아온 자료를 서지와 자료로 넣는다. 여러 도서관이 가진 같은 ISBN은 서지 하나로 묶는다")
		void insertsBooksAndItems() {
			// given: 1번 책은 강남과 강동이 함께 가지고, 2번 책은 강동만 가진다
			source.put("MA", KEYWORD, record("MA", 1));
			source.put("MB", KEYWORD, record("MB", 11, isbn(1)), record("MB", 12, isbn(2)));

			// when
			HoldingImportSummary summary = run(200, 1000);

			// then
			assertThat(summary.stopReason()).isEqualTo(StopReason.ALL_FETCHED);
			assertThat(summary.calls()).isEqualTo(LIBRARIES);
			assertThat(summary.fetched()).isEqualTo(3);
			assertThat(summary.insertedBooks()).isEqualTo(2);
			assertThat(summary.insertedItems()).isEqualTo(3);
			assertThat(summary.alreadyPresent()).isZero();
			assertThat(summary.skipped()).isEmpty();
			assertThat(summary.failedTargets()).isZero();
			assertThat(summary.fetchTime()).isNotNull();
			assertThat(summary.writeTime()).isPositive();

			BibRecord shared = bibRecordRepository.findByIsbn13(isbn(1)).orElseThrow();
			Item gangnamItem = itemRepository.findByLibraryIdAndBarcode(gangnam.getId(), "EMA000000001").orElseThrow();
			Item gangdongItem = itemRepository.findByLibraryIdAndBarcode(gangdong.getId(), "EMB000000011").orElseThrow();
			assertThat(gangnamItem.getBibRecord().getId()).isEqualTo(shared.getId());
			assertThat(gangdongItem.getBibRecord().getId()).isEqualTo(shared.getId());
		}

		@Test
		@DisplayName("서지와 자료의 값은 다듬은 대로 들어가고, 자료는 대출 가능하고 상호대차가 허용된 상태다")
		void storedValues() {
			source.put("MA", KEYWORD, new HoldingRecord(9_000_000_001L, "MA", "EMA000000001", "아813.8-합1",
					"[강남]어린이실서고(직원문의)", " 합성 도서 1 ", "2", "둘째 권", "합성 저자 글", "합성 출판사",
					"2000(2002년 복간)", "8985130692", true));

			run(200, 1000);

			BibRecord book = bibRecordRepository.findByIsbn13("9788985130691").orElseThrow();
			assertThat(book.getTitle()).isEqualTo("합성 도서 1");
			assertThat(book.getVolume()).isEqualTo("2");
			assertThat(book.getVolumeTitle()).isEqualTo("둘째 권");
			assertThat(book.getAuthor()).isEqualTo("합성 저자 글");
			assertThat(book.getPublisher()).isEqualTo("합성 출판사");
			assertThat(book.getPublishedYear()).isEqualTo((short) 2000);
			assertThat(book.getKdc()).isEqualTo("813.8");

			Item item = itemRepository.findByLibraryIdAndBarcode(gangnam.getId(), "EMA000000001").orElseThrow();
			assertThat(item.getSourceBookKey()).isEqualTo(9_000_000_001L);
			assertThat(item.getCallNumber()).isEqualTo("아813.8-합1");
			assertThat(item.getShelfLocation()).isEqualTo("어린이실서고");
			assertThat(item.getMaterialType().getCode()).isEqualTo("CHILDREN");
			assertThat(item.getStatus()).isEqualTo(ItemStatus.AVAILABLE);
			assertThat(item.isInterlibraryLendable()).isTrue();
			assertThat(item.getAcquiredAt()).isNull();
			assertThat(item.getAccessoryNote()).isEqualTo("부록 있음");
		}

		@Test
		@DisplayName("이미 있는 서지는 새로 만들지 않고 그대로 쓴다")
		void reusesExistingBook() {
			// given: 같은 ISBN의 서지가 먼저 들어 있다
			BibRecord existing = bibRecordRepository.save(BookFixtures.bibRecord(isbn(1)));
			source.put("MA", KEYWORD, record("MA", 1));

			// when
			HoldingImportSummary summary = run(200, 1000);

			// then
			assertThat(summary.insertedBooks()).isZero();
			assertThat(summary.insertedItems()).isEqualTo(1);
			Item item = itemRepository.findByLibraryIdAndBarcode(gangnam.getId(), "EMA000000001").orElseThrow();
			assertThat(item.getBibRecord().getId()).isEqualTo(existing.getId());
			assertThat(item.getBibRecord().getTitle()).isEqualTo("테스트 도서 " + isbn(1));
		}

		@Test
		@DisplayName("규칙에 걸린 자료는 건너뛰고 이유별로 센다. 나머지는 넣는다")
		void skipsAndCounts() {
			source.put("MA", KEYWORD,
					record("MA", 1),
					record("MA", 2, null),
					record("MA", 3, "  "),
					record("MA", 4, "979119998004"),
					new HoldingRecord(9_000_000_005L, "MA", "EMA000000005", null, null, " ", null, null, null, null,
							null, isbn(5), false),
					// 강남을 불렀는데 강동의 자료가 섞여 왔다
					record("MB", 6));

			HoldingImportSummary summary = run(200, 1000);

			assertThat(summary.fetched()).isEqualTo(6);
			assertThat(summary.insertedItems()).isEqualTo(1);
			assertThat(summary.skipped()).containsOnly(
					entry(HoldingSkipReason.NO_ISBN, 2),
					entry(HoldingSkipReason.INVALID_ISBN, 1),
					entry(HoldingSkipReason.MISSING_REQUIRED_VALUE, 1),
					entry(HoldingSkipReason.OTHER_LIBRARY, 1));
			assertThat(itemRepository.findByLibraryIdAndBarcode(gangdong.getId(), "EMB000000006")).isEmpty();
		}
	}

	@Nested
	@DisplayName("다시 넣지 않기")
	class Idempotent {

		@Test
		@DisplayName("다 받은 뒤 다시 실행하면 바깥을 부르지도, 넣지도 않는다")
		void rerunDoesNothing() {
			// given
			source.put("MA", KEYWORD, record("MA", 1), record("MA", 2));
			run(200, 1000);
			source.forgetCalls();
			long books = bibRecordRepository.count();
			long items = itemRepository.count();

			// when
			HoldingImportSummary second = run(200, 1000);

			// then
			assertThat(source.calls()).isEmpty();
			assertThat(second.calls()).isZero();
			assertThat(second.insertedItems()).isZero();
			assertThat(second.stopReason()).isEqualTo(StopReason.ALL_FETCHED);
			assertThat(bibRecordRepository.count()).isEqualTo(books);
			assertThat(itemRepository.count()).isEqualTo(items);
		}

		@Test
		@DisplayName("이미 들어 있는 고유키나 등록번호의 자료, 같은 쪽에서 겹친 자료는 넣지 않고 센다")
		void alreadyPresent() {
			// given: 강남에 고유키가 같은 자료 하나, 등록번호만 같은 자료 하나가 먼저 들어 있다
			BibRecord book = bibRecordRepository.save(BookFixtures.bibRecord(isbn(90)));
			var general = materialTypeRepository.findById("GENERAL").orElseThrow();
			itemRepository.save(Item.builder().library(gangnam).bibRecord(book).sourceBookKey(9_000_000_001L)
					.barcode("OLD-1").materialType(general).status(ItemStatus.ON_LOAN).interlibraryLendable(true)
					.build());
			itemRepository.save(Item.builder().library(gangnam).bibRecord(book).barcode("EMA000000002")
					.materialType(general).status(ItemStatus.AVAILABLE).interlibraryLendable(true).build());
			source.put("MA", KEYWORD,
					record("MA", 1),           // 고유키가 이미 있다
					record("MA", 2),           // 등록번호가 이미 있다
					record("MA", 3),
					record("MA", 3),           // 같은 쪽에서 겹친다
					record("MA", 4));

			// when
			HoldingImportSummary summary = run(200, 1000);

			// then
			assertThat(summary.fetched()).isEqualTo(5);
			assertThat(summary.insertedItems()).isEqualTo(2);
			assertThat(summary.alreadyPresent()).isEqualTo(3);
			// 먼저 들어 있던 자료는 건드리지 않는다. 대출 중이던 상태가 그대로다
			assertThat(itemRepository.findByLibraryIdAndBarcode(gangnam.getId(), "OLD-1").orElseThrow().getStatus())
					.isEqualTo(ItemStatus.ON_LOAN);
		}
	}

	@Nested
	@DisplayName("이어받기")
	class Resuming {

		/** 강남 5권, 강동 3권. 2권씩 받으면 강남은 3쪽, 강동은 2쪽이다 */
		private void fiveAndThree() {
			source.put("MA", KEYWORD, record("MA", 1), record("MA", 2), record("MA", 3), record("MA", 4),
					record("MA", 5));
			source.put("MB", KEYWORD, record("MB", 11), record("MB", 12), record("MB", 13));
		}

		@Test
		@DisplayName("모든 조합의 한 쪽씩을 받은 뒤에 다음 쪽으로 넘어간다")
		void breadthFirst() {
			fiveAndThree();

			HoldingImportSummary summary = run(2, 1000);

			// 한 바퀴 22번, 둘째 바퀴에 강남과 강동의 2쪽, 셋째 바퀴에 강남의 3쪽
			assertThat(summary.calls()).isEqualTo(LIBRARIES + 2 + 1);
			assertThat(source.calls().subList(0, 2)).containsExactly("MA|가|1", "MB|가|1");
			assertThat(source.calls().subList(LIBRARIES, LIBRARIES + 3))
					.containsExactly("MA|가|2", "MB|가|2", "MA|가|3");
			assertThat(summary.insertedItems()).isEqualTo(8);
			assertThat(summary.stopReason()).isEqualTo(StopReason.ALL_FETCHED);
		}

		@Test
		@DisplayName("호출 상한에 닿으면 멈추고 어디까지 받았는지 적어 둔다. 다시 실행하면 그다음 쪽부터 받는다")
		void stopsAtCallLimitAndResumes() {
			// given
			fiveAndThree();

			// when: 한 바퀴 22번에 한 번만 더 부를 수 있다
			HoldingImportSummary first = run(2, LIBRARIES + 1);

			// then: 강남은 2쪽까지, 강동은 1쪽까지 받았다
			assertThat(first.stopReason()).isEqualTo(StopReason.CALL_LIMIT_REACHED);
			assertThat(first.calls()).isEqualTo(LIBRARIES + 1);
			assertThat(first.insertedItems()).isEqualTo(6);
			assertThat(progressOf(gangnam).getLastPage()).isEqualTo(2);
			assertThat(progressOf(gangnam).getTotalCount()).isEqualTo(5);
			assertThat(progressOf(gangnam).isCompleted()).isFalse();
			assertThat(progressOf(gangdong).getLastPage()).isEqualTo(1);

			// when: 다시 실행한다
			source.forgetCalls();
			HoldingImportSummary second = run(2, 1000);

			// then: 남은 두 쪽만 부르고, 이미 받은 쪽은 다시 부르지 않는다
			assertThat(source.calls()).containsExactly("MA|가|3", "MB|가|2");
			assertThat(second.calls()).isEqualTo(2);
			assertThat(second.insertedItems()).isEqualTo(2);
			assertThat(second.alreadyPresent()).isZero();
			assertThat(second.stopReason()).isEqualTo(StopReason.ALL_FETCHED);
			assertThat(progressOf(gangnam).isCompleted()).isTrue();
			assertThat(progressOf(gangdong).isCompleted()).isTrue();
		}

		@Test
		@DisplayName("쪽 크기를 바꾸면 처음부터 다시 받는다. 이미 넣은 자료는 다시 넣지 않는다")
		void pageSizeChangeRestarts() {
			// given: 2권씩 다 받았다
			source.put("MA", KEYWORD, record("MA", 1), record("MA", 2), record("MA", 3));
			run(2, 1000);
			source.forgetCalls();

			// when: 3권씩으로 바꿔 실행한다
			HoldingImportSummary summary = run(3, 1000);

			// then: 모든 도서관을 1쪽부터 다시 부른다
			assertThat(source.calls()).hasSize(LIBRARIES).contains("MA|가|1");
			assertThat(summary.fetched()).isEqualTo(3);
			assertThat(summary.insertedItems()).isZero();
			assertThat(summary.alreadyPresent()).isEqualTo(3);
			assertThat(progressOf(gangnam).getPageSize()).isEqualTo(3);
			assertThat(progressOf(gangnam).getLastPage()).isEqualTo(1);
			assertThat(progressOf(gangnam).isCompleted()).isTrue();
		}
	}

	@Nested
	@DisplayName("실패")
	class Failing {

		@ParameterizedTest(name = "{0} → {1}")
		@CsvSource({
				"QUOTA_EXCEEDED, QUOTA_EXCEEDED",
				"REJECTED, REJECTED",
				"UNAVAILABLE, SOURCE_UNAVAILABLE",
				"INVALID_RESPONSE, INVALID_RESPONSE",
		})
		@DisplayName("다시 해도 소용없는 실패가 나면 바로 멈춘다. 그때까지 넣은 것과 기록은 남는다")
		void stopsOnPermanentFailure(Reason reason, StopReason expected) {
			// given: 두 번째 호출(강동)에서 실패한다
			source.put("MA", KEYWORD, record("MA", 1));
			source.put("MB", KEYWORD, record("MB", 11));
			source.failAtCall(2, reason);

			// when
			HoldingImportSummary summary = run(200, 1000);

			// then
			assertThat(summary.stopReason()).isEqualTo(expected);
			assertThat(summary.calls()).isEqualTo(2);
			assertThat(source.calls()).containsExactly("MA|가|1", "MB|가|1");
			assertThat(summary.insertedItems()).isEqualTo(1);
			assertThat(itemRepository.findByLibraryIdAndBarcode(gangnam.getId(), "EMA000000001")).isPresent();
			assertThat(progressOf(gangnam).isCompleted()).isTrue();
			assertThat(progressRepository.findByLibraryIdAndKeyword(gangdong.getId(), KEYWORD)).isEmpty();
		}

		@Test
		@DisplayName("잠깐의 오류가 풀리지 않는 조합은 이번에는 넘어가고 나머지를 계속 받는다. 같은 실행에서 다시 두드리지 않는다")
		void skipsTemporarilyFailingTarget() {
			// given: 강동만 계속 실패한다. 강남은 두 쪽이라 둘째 바퀴가 있다
			source.put("MA", KEYWORD, record("MA", 1), record("MA", 2), record("MA", 3));
			source.put("MB", KEYWORD, record("MB", 11));
			source.failFor("MB", Reason.TEMPORARY);

			// when
			HoldingImportSummary summary = run(2, 1000);

			// then
			assertThat(summary.stopReason()).isEqualTo(StopReason.SOME_TARGETS_FAILED);
			assertThat(summary.failedTargets()).isEqualTo(1);
			assertThat(summary.insertedItems()).isEqualTo(3);
			assertThat(source.calls()).filteredOn(call -> call.startsWith("MB|")).hasSize(1);
			assertThat(summary.calls()).isEqualTo(LIBRARIES + 1);
		}

		@Test
		@DisplayName("넘어갔던 조합은 다음 실행에서 다시 받는다")
		void retriesFailedTargetOnNextRun() {
			// given
			source.put("MB", KEYWORD, record("MB", 11));
			source.failFor("MB", Reason.TEMPORARY);
			run(200, 1000);
			source.stopFailing();
			source.forgetCalls();

			// when
			HoldingImportSummary second = run(200, 1000);

			// then
			assertThat(source.calls()).containsExactly("MB|가|1");
			assertThat(second.insertedItems()).isEqualTo(1);
			assertThat(second.stopReason()).isEqualTo(StopReason.ALL_FETCHED);
		}
	}
}
