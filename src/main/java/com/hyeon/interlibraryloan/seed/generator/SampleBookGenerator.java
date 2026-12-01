package com.hyeon.interlibraryloan.seed.generator;

import com.hyeon.interlibraryloan.domain.book.vo.Isbn;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 시험용 책을 정한다. DB에 넣지는 않는다.
 * <p>
 * 서비스 키가 없어도 API를 바로 눌러볼 수 있게 하는 시험용 데이터다. 실제 소장 자료는 load 프로필로 따로 받아 넣는다.
 * 제목과 저자는 지어낸 것이고, ISBN은 형식만 맞춘 값이다.
 * <ul>
 *   <li>서지 {@value #BOOK_COUNT}건. 서지마다 도서관 {@value #COPIES_PER_BOOK}곳이 한 권씩 가진다.</li>
 *   <li>도서관은 코드 순서로 돌아가며 배정한다. 같은 도서관 목록이면 항상 같은 결과가 나온다.</li>
 *   <li>{@value #ACCESSORY_BOOK_NO}번은 부록이 딸린 책이다. 반납할 때 부록 확인을 눌러볼 수 있다.</li>
 *   <li>{@value #REFERENCE_BOOK_NO}번은 참고자료다. 상호대차가 안 되는 유형이라 신청하면 차단된다.</li>
 * </ul>
 */
public final class SampleBookGenerator {

	public static final int BOOK_COUNT = 12;
	public static final int COPIES_PER_BOOK = 3;
	public static final int ACCESSORY_BOOK_NO = 11;
	public static final int REFERENCE_BOOK_NO = 12;

	/** 979(책) 11(한국) 뒤에 실제로 쓰일 가능성이 낮은 번호를 붙인 앞 9자리 */
	private static final String ISBN_PREFIX = "979119999";

	private SampleBookGenerator() {
	}

	/**
	 * @param referenceDate 기준일. 입수일을 이날의 1년 전으로 두어 신간 제한에 걸리지 않게 한다
	 * @throws IllegalArgumentException 도서관이 {@value #COPIES_PER_BOOK}곳보다 적은 경우
	 */
	public static List<SampleBookSeed> generate(List<String> libraryCodes, LocalDate referenceDate) {
		List<String> codes = libraryCodes.stream().sorted().toList();
		if (codes.size() < COPIES_PER_BOOK) {
			throw new IllegalArgumentException("도서관이 " + COPIES_PER_BOOK + "곳 이상 있어야 합니다: " + codes.size());
		}
		LocalDate acquiredAt = referenceDate.minusYears(1);

		List<SampleBookSeed> books = new ArrayList<>();
		for (int no = 1; no <= BOOK_COUNT; no++) {
			String label = String.format("%02d", no);
			List<SampleItemSeed> items = new ArrayList<>();
			for (int copy = 0; copy < COPIES_PER_BOOK; copy++) {
				String code = codes.get(((no - 1) * COPIES_PER_BOOK + copy) % codes.size());
				items.add(new SampleItemSeed(
						code,
						"SMP-" + code + "-" + label,
						"813.7-합" + label,
						"종합자료실",
						no == REFERENCE_BOOK_NO ? "REFERENCE" : "GENERAL",
						no == ACCESSORY_BOOK_NO ? "별책 부록 1권" : null,
						acquiredAt));
			}
			books.add(new SampleBookSeed(isbnOf(no), titleOf(no, label), "합성 저자 " + label, "합성 출판사",
					(short) 2020, "813.7", items));
		}
		return books;
	}

	private static String titleOf(int no, String label) {
		String title = "합성 도서 " + label;
		if (no == ACCESSORY_BOOK_NO) {
			return title + " (부록 있음)";
		}
		if (no == REFERENCE_BOOK_NO) {
			return title + " (참고자료)";
		}
		return title;
	}

	/** 앞 12자리에 맞는 검증 숫자는 하나뿐이라, 0부터 9까지 붙여 보고 ISBN으로 받아들여지는 것을 고른다 */
	private static String isbnOf(int no) {
		String first12 = ISBN_PREFIX + String.format("%03d", no);
		for (int digit = 0; digit <= 9; digit++) {
			var isbn = Isbn.tryParse(first12 + digit);
			if (isbn.isPresent()) {
				return isbn.get().value();
			}
		}
		throw new IllegalStateException("검증 숫자를 찾지 못했습니다: " + first12);
	}
}
