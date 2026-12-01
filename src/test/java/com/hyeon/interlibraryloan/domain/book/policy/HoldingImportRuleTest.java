package com.hyeon.interlibraryloan.domain.book.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.domain.book.type.HoldingSkipReason;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportResult;
import com.hyeon.interlibraryloan.domain.book.vo.ImportedHolding;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 받아온 소장 자료를 다듬는 규칙. Spring 없이 확인하고, 기대값은 손으로 적었다.
 * 예시 값의 모양은 실제 응답에서 본 것을 따랐고, 제목과 번호는 지어낸 것이다.
 */
class HoldingImportRuleTest {

	static final String ISBN_13 = "9791199990012";

	/** 값이 다 들어 있는 한 권. 필요한 값만 바꿔서 쓴다 */
	private static HoldingRecord record(Long key, String library, String barcode, String title, String isbn) {
		return new HoldingRecord(key, library, barcode, "813.7-합01", "[시험]4층 종합자료실", title, "1", "첫째 권",
				"합성 저자 지음", "합성 출판사", "2020", isbn, false);
	}

	private static HoldingRecord full() {
		return record(9000000001L, "MA", "EMA000000001", "합성 도서 01", ISBN_13);
	}

	private static HoldingRecord withShelfAndCallNumber(String shelfLocation, String callNumber) {
		return new HoldingRecord(9000000001L, "MA", "EMA000000001", callNumber, shelfLocation, "합성 도서 01", null,
				null, "합성 저자", "합성 출판사", "2020", ISBN_13, false);
	}

	private static ImportedHolding accepted(HoldingRecord record) {
		HoldingImportResult result = HoldingImportRule.convert(record);
		assertThat(result.isSkipped()).as("건너뛰지 않아야 한다: %s", result.skipReason()).isFalse();
		return result.holding();
	}

	private static void assertSkipped(HoldingRecord record, HoldingSkipReason expected) {
		HoldingImportResult result = HoldingImportRule.convert(record);
		assertThat(result.isSkipped()).isTrue();
		assertThat(result.skipReason()).isEqualTo(expected);
		assertThat(result.holding()).isNull();
	}

	@Nested
	@DisplayName("넣을 수 있는 자료")
	class Accepted {

		@Test
		@DisplayName("서지와 자료에 필요한 값을 모두 채운다")
		void allValues() {
			ImportedHolding holding = accepted(full());

			assertThat(holding.isbn().value()).isEqualTo(ISBN_13);
			assertThat(holding.title()).isEqualTo("합성 도서 01");
			assertThat(holding.volume()).isEqualTo("1");
			assertThat(holding.volumeTitle()).isEqualTo("첫째 권");
			assertThat(holding.author()).isEqualTo("합성 저자 지음");
			assertThat(holding.publisher()).isEqualTo("합성 출판사");
			assertThat(holding.publishedYear()).isEqualTo((short) 2020);
			assertThat(holding.kdc()).isEqualTo("813.7");
			assertThat(holding.sourceBookKey()).isEqualTo(9000000001L);
			assertThat(holding.libraryCode()).isEqualTo("MA");
			assertThat(holding.barcode()).isEqualTo("EMA000000001");
			assertThat(holding.callNumber()).isEqualTo("813.7-합01");
			assertThat(holding.shelfLocation()).isEqualTo("4층 종합자료실");
			assertThat(holding.materialTypeCode()).isEqualTo("GENERAL");
			assertThat(holding.accessoryNote()).isNull();
		}

		@ParameterizedTest(name = "{0} → {1}")
		@CsvSource({
				"9791199990012, 9791199990012",
				"979-11-99990-01-2, 9791199990012",
				"' 9791199990012 ', 9791199990012",
				// 10자리는 앞에 978을 붙이고 검증 숫자를 다시 계산한다
				"8985130692, 9788985130691",
		})
		@DisplayName("ISBN은 하이픈과 공백을 빼고 13자리로 맞춘다")
		void isbn(String raw, String expected) {
			assertThat(accepted(record(1L, "MA", "B1", "제목", raw)).isbn().value()).isEqualTo(expected);
		}

		@Test
		@DisplayName("글자 값은 앞뒤 공백을 빼고, 비어 있으면 없는 것으로 본다")
		void trimsAndBlanks() {
			ImportedHolding holding = accepted(new HoldingRecord(1L, " MA ", " B1 ", "  ", "   ", "  제목  ", " ",
					"", " 저자 ", "  ", null, ISBN_13, false));

			assertThat(holding.libraryCode()).isEqualTo("MA");
			assertThat(holding.barcode()).isEqualTo("B1");
			assertThat(holding.title()).isEqualTo("제목");
			assertThat(holding.author()).isEqualTo("저자");
			assertThat(holding.volume()).isNull();
			assertThat(holding.volumeTitle()).isNull();
			assertThat(holding.publisher()).isNull();
			assertThat(holding.callNumber()).isNull();
			assertThat(holding.shelfLocation()).isNull();
			assertThat(holding.publishedYear()).isNull();
			assertThat(holding.kdc()).isNull();
			assertThat(holding.materialTypeCode()).isEqualTo("GENERAL");
		}

		@Test
		@DisplayName("제목과 저자는 권차나 역할어가 붙어 있어도 받은 그대로 둔다")
		void keepsTitleAndAuthor() {
			ImportedHolding holding = accepted(new HoldingRecord(1L, "MA", "B1", null, null,
					"합성 도서 01. 1 : 첫째 권", "1", "첫째 권", "합성 저자 지음 ; 합성 역자 옮김", null, "2020", ISBN_13,
					false));

			assertThat(holding.title()).isEqualTo("합성 도서 01. 1 : 첫째 권");
			assertThat(holding.author()).isEqualTo("합성 저자 지음 ; 합성 역자 옮김");
		}

		@Test
		@DisplayName("부록이 있으면 부록 있음으로 적는다")
		void appendix() {
			ImportedHolding holding = accepted(new HoldingRecord(1L, "MA", "B1", null, null, "제목", null, null, null,
					null, null, ISBN_13, true));

			assertThat(holding.accessoryNote()).isEqualTo("부록 있음");
		}

		@Test
		@DisplayName("컬럼보다 긴 제목은 잘라 넣는다")
		void cutsLongTitle() {
			ImportedHolding holding = accepted(record(1L, "MA", "B1", "가".repeat(600), ISBN_13));

			assertThat(holding.title()).hasSize(500);
		}
	}

	@Nested
	@DisplayName("건너뛰는 자료")
	class Skipped {

		@Test
		@DisplayName("책 고유키, 도서관 코드, 등록번호, 제목이 없으면 건너뛴다")
		void missingRequired() {
			assertSkipped(record(null, "MA", "B1", "제목", ISBN_13), HoldingSkipReason.MISSING_REQUIRED_VALUE);
			assertSkipped(record(1L, null, "B1", "제목", ISBN_13), HoldingSkipReason.MISSING_REQUIRED_VALUE);
			assertSkipped(record(1L, "MA", " ", "제목", ISBN_13), HoldingSkipReason.MISSING_REQUIRED_VALUE);
			assertSkipped(record(1L, "MA", "B1", "", ISBN_13), HoldingSkipReason.MISSING_REQUIRED_VALUE);
		}

		@Test
		@DisplayName("등록번호가 30자를 넘으면 건너뛴다. 잘라 넣으면 다른 책과 번호가 겹칠 수 있다")
		void barcodeTooLong() {
			assertThat(HoldingImportRule.convert(record(1L, "MA", "B".repeat(30), "제목", ISBN_13)).isSkipped())
					.isFalse();
			assertSkipped(record(1L, "MA", "B".repeat(31), "제목", ISBN_13),
					HoldingSkipReason.MISSING_REQUIRED_VALUE);
		}

		@ParameterizedTest
		@NullSource
		@ValueSource(strings = {"", "   "})
		@DisplayName("ISBN이 없으면 건너뛴다")
		void noIsbn(String isbn) {
			assertSkipped(record(1L, "MA", "B1", "제목", isbn), HoldingSkipReason.NO_ISBN);
		}

		@ParameterizedTest
		@ValueSource(strings = {
				"979119999001",        // 12자리
				"897070116",           // 9자리
				"9791199990013",       // 13자리 검증 숫자 틀림
				"0306406153",          // 10자리 검증 숫자 틀림
				"978-89-7 199-0010-2", // 자릿수가 맞지 않음
				"미상"
		})
		@DisplayName("ISBN의 자릿수나 검증 숫자가 맞지 않으면 건너뛴다")
		void invalidIsbn(String isbn) {
			assertSkipped(record(1L, "MA", "B1", "제목", isbn), HoldingSkipReason.INVALID_ISBN);
		}

		@Test
		@DisplayName("필수 값이 없는 것을 ISBN보다 먼저 본다")
		void requiredFirst() {
			assertSkipped(record(1L, "MA", "B1", null, null), HoldingSkipReason.MISSING_REQUIRED_VALUE);
		}
	}

	@Nested
	@DisplayName("출판 연도")
	class PublishedYear {

		@ParameterizedTest(name = "{0} → {1}")
		@CsvSource({
				"2020, 2020",
				"2000(2002년 복간), 2000",
				"1994(2008인쇄), 1994",
				"c1999, 1999",
				"'[2015]', 2015",
		})
		@DisplayName("처음 나오는 네 자리 숫자를 쓴다")
		void firstFourDigits(String raw, short expected) {
			assertThat(HoldingImportRule.publishedYearOf(raw)).isEqualTo(expected);
		}

		@ParameterizedTest
		@NullSource
		@ValueSource(strings = {"", "미상", "99", "20세기"})
		@DisplayName("네 자리 숫자가 없으면 비워 둔다")
		void none(String raw) {
			assertThat(HoldingImportRule.publishedYearOf(raw)).isNull();
		}
	}

	@Nested
	@DisplayName("분류 번호")
	class Kdc {

		@ParameterizedTest(name = "{0} → {1}")
		@CsvSource({
				"813.6-ㅈ578가, 813.6",
				"843.6-ㄴ66ㅇ-1, 843.6",
				"005-ㄱ12, 005",
				"아813.8-ㄱ12, 813.8",
				"R031-ㅎ12, 031",
				"911.0599-ㅎ12, 911.0599",
		})
		@DisplayName("청구기호에 처음 나오는 세 자리 숫자와 소수 부분을 쓴다")
		void fromCallNumber(String callNumber, String expected) {
			assertThat(HoldingImportRule.kdcOf(callNumber)).isEqualTo(expected);
		}

		@ParameterizedTest
		@NullSource
		@ValueSource(strings = {"", "ㄱ12", "1999-12", "12-ㄱ"})
		@DisplayName("딱 세 자리인 숫자가 없으면 비워 둔다")
		void none(String callNumber) {
			assertThat(HoldingImportRule.kdcOf(callNumber)).isNull();
		}
	}

	@Nested
	@DisplayName("자료실과 자료 유형")
	class ShelfAndType {

		@ParameterizedTest(name = "{0} → {1}")
		@CsvSource({
				"[강남]4층 종합자료실, 4층 종합자료실",
				"'  [정독] 어린이실 ', 어린이실",
				"종합자료실, 종합자료실",
				"[강남]서고(종합실직원문의), 서고",
				"[강남]어린이실서고(직원문의), 어린이실서고",
				"'[강동]서고-2 (사서에게 문의)', 서고-2",
				"[강남]1층 어린이실_교과6학년, 1층 어린이실_교과6학년",
		})
		@DisplayName("자료실 이름에서 앞의 도서관 표시와 괄호 안의 안내를 뗀다")
		void shelfLocation(String raw, String expected) {
			assertThat(HoldingImportRule.shelfLocationOf(raw)).isEqualTo(expected);
		}

		@ParameterizedTest
		@NullSource
		@ValueSource(strings = {"", "  ", "[강남]", "[강남]  ", "[강남](직원문의)"})
		@DisplayName("자료실 이름이 없거나 도서관 표시와 안내뿐이면 비워 둔다")
		void noShelfLocation(String raw) {
			assertThat(HoldingImportRule.shelfLocationOf(raw)).isNull();
		}

		@ParameterizedTest(name = "{0} → {1}")
		@CsvSource({
				"4층 종합자료실, GENERAL",
				"서고, GENERAL",
				"4층 청소년도서, GENERAL",
				"1층 도담놀이터, GENERAL",
				"1층 어린이실, CHILDREN",
				"어린이실서고, CHILDREN",
				"1층 어린이실_교과6학년, CHILDREN",
				"유아자료실, CHILDREN",
				"참고자료실, REFERENCE",
				"연속간행물실, PERIODICAL",
				"정기간행물실, PERIODICAL",
				"귀중본서고, RARE",
		})
		@DisplayName("자료 유형은 자료실 이름으로 짐작하고, 짐작할 수 없으면 일반이다")
		void materialType(String shelfLocation, String expected) {
			assertThat(HoldingImportRule.materialTypeCodeOf(shelfLocation)).isEqualTo(expected);
		}

		@Test
		@DisplayName("내줄 수 없는 유형을 먼저 본다. 어린이 참고자료는 참고자료다")
		void restrictiveFirst() {
			assertThat(HoldingImportRule.materialTypeCodeOf("어린이 참고자료")).isEqualTo("REFERENCE");
			assertThat(HoldingImportRule.materialTypeCodeOf("어린이 잡지")).isEqualTo("PERIODICAL");
		}

		@Test
		@DisplayName("자료실 이름이 없으면 일반이다")
		void noShelfLocationIsGeneral() {
			assertThat(HoldingImportRule.materialTypeCodeOf(null)).isEqualTo("GENERAL");
		}

		@Test
		@DisplayName("다듬은 자료실 이름으로 자료 유형을 정한다")
		void typeFromCleanedShelf() {
			ImportedHolding holding = accepted(withShelfAndCallNumber("[강남]어린이실서고(직원문의)", "아813.8-ㄱ12"));

			assertThat(holding.shelfLocation()).isEqualTo("어린이실서고");
			assertThat(holding.materialTypeCode()).isEqualTo("CHILDREN");
			assertThat(holding.kdc()).isEqualTo("813.8");
		}
	}
}
