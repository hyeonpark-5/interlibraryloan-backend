package com.hyeon.interlibraryloan.seed.generator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.book.domain.vo.Isbn;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 시험용 책 생성 규칙. Spring 없이 확인한다.
 */
class SampleBookGeneratorTest {

	static final LocalDate REFERENCE = LocalDate.parse("2026-11-25");

	/** 일부러 순서를 섞어 넣는다. 생성기는 코드 순서로 정렬해서 쓴다 */
	static final List<String> CODES = List.of("MD", "MA", "MC", "MB", "ME");

	List<SampleBookSeed> books = SampleBookGenerator.generate(CODES, REFERENCE);

	@Test
	@DisplayName("서지 12건을 만들고, 서지마다 서로 다른 도서관 3곳이 한 권씩 가진다")
	void counts() {
		assertThat(books).hasSize(12);
		assertThat(books).allSatisfy(book -> {
			assertThat(book.items()).hasSize(3);
			assertThat(book.items()).extracting(SampleItemSeed::libraryCode).doesNotHaveDuplicates();
		});
	}

	@Test
	@DisplayName("도서관은 코드 순서로 돌아가며 배정한다")
	void librariesRotateInCodeOrder() {
		assertThat(books.get(0).items()).extracting(SampleItemSeed::libraryCode).containsExactly("MA", "MB", "MC");
		assertThat(books.get(1).items()).extracting(SampleItemSeed::libraryCode).containsExactly("MD", "ME", "MA");
		assertThat(books.get(2).items()).extracting(SampleItemSeed::libraryCode).containsExactly("MB", "MC", "MD");
	}

	@Test
	@DisplayName("ISBN은 서로 다르고 모두 검증 숫자가 맞는 13자리다")
	void isbns() {
		assertThat(books).extracting(SampleBookSeed::isbn13).doesNotHaveDuplicates();
		assertThat(books).allSatisfy(book -> assertThat(Isbn.tryParse(book.isbn13())).isPresent());
		// 앞 12자리 979119999001에 1과 3을 번갈아 곱해 더하면 118이라, 검증 숫자는 10에서 8을 뺀 2다
		assertThat(books.get(0).isbn13()).isEqualTo("9791199990012");
	}

	@Test
	@DisplayName("등록번호는 도서관 코드와 책 번호로 만들어 같은 도서관 안에서 겹치지 않는다")
	void barcodes() {
		assertThat(books.get(0).items().get(0).barcode()).isEqualTo("SMP-MA-01");
		assertThat(books.stream().flatMap(book -> book.items().stream()).map(SampleItemSeed::barcode))
				.doesNotHaveDuplicates();
	}

	@Test
	@DisplayName("11번은 부록이 딸린 책이고, 12번은 참고자료이고, 나머지는 부록 없는 일반 자료다")
	void specialBooks() {
		assertThat(books.get(10).title()).isEqualTo("합성 도서 11 (부록 있음)");
		assertThat(books.get(10).items()).allSatisfy(item -> {
			assertThat(item.accessoryNote()).isEqualTo("별책 부록 1권");
			assertThat(item.materialTypeCode()).isEqualTo("GENERAL");
		});

		assertThat(books.get(11).title()).isEqualTo("합성 도서 12 (참고자료)");
		assertThat(books.get(11).items()).allSatisfy(item -> {
			assertThat(item.accessoryNote()).isNull();
			assertThat(item.materialTypeCode()).isEqualTo("REFERENCE");
		});

		assertThat(books.subList(0, 10)).allSatisfy(book -> assertThat(book.items()).allSatisfy(item -> {
			assertThat(item.accessoryNote()).isNull();
			assertThat(item.materialTypeCode()).isEqualTo("GENERAL");
		}));
	}

	@Test
	@DisplayName("입수일은 기준일의 1년 전이다")
	void acquiredAt() {
		assertThat(books.get(0).items().get(0).acquiredAt()).isEqualTo(LocalDate.parse("2025-11-25"));
	}

	@Test
	@DisplayName("같은 입력이면 항상 같은 결과가 나온다")
	void deterministic() {
		assertThat(SampleBookGenerator.generate(List.of("MA", "MB", "MC", "MD", "ME"), REFERENCE)).isEqualTo(books);
	}

	@Test
	@DisplayName("도서관이 3곳보다 적으면 만들 수 없다")
	void tooFewLibraries() {
		assertThatThrownBy(() -> SampleBookGenerator.generate(List.of("MA", "MB"), REFERENCE))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
