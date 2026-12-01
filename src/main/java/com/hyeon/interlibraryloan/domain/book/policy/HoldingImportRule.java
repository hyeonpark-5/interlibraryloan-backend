package com.hyeon.interlibraryloan.domain.book.policy;

import com.hyeon.interlibraryloan.domain.book.type.HoldingSkipReason;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportResult;
import com.hyeon.interlibraryloan.domain.book.vo.ImportedHolding;
import com.hyeon.interlibraryloan.domain.book.vo.Isbn;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingRecord;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 바깥에서 받아온 소장 자료 한 권을 우리 서지와 자료에 넣을 수 있게 다듬는 규칙.
 * <p>
 * Spring과 엔티티에 의존하지 않는 순수 규칙이다. 바깥 데이터는 값이 비어 있거나 모양이 제각각이라,
 * 무엇을 건너뛰고 무엇을 어떻게 고쳐 넣는지를 여기 한 곳에 모아 둔다.
 * <ul>
 *   <li>책 고유키, 도서관 코드, 등록번호, 제목이 없으면 건너뛴다. 등록번호가 컬럼보다 길어도 건너뛴다.</li>
 *   <li>ISBN이 없거나 틀리면 건너뛴다. 서지를 ISBN으로 묶기 때문이다. 10자리는 13자리로 바꾼다.</li>
 *   <li>글자 값은 앞뒤 공백을 빼고, 비어 있으면 없는 것으로 본다. 컬럼보다 길면 잘라 넣는다.</li>
 *   <li>출판 연도는 처음 나오는 네 자리 숫자만 쓴다. 예) "2000(2002년 복간)"은 2000</li>
 *   <li>분류 번호는 청구기호에 처음 나오는 딱 세 자리인 숫자와 소수 부분이다. 예) "813.6-ㅈ578가"는 813.6</li>
 *   <li>자료실 이름에서 앞의 도서관 표시와 괄호 안의 안내를 뗀다.
 *       예) "[강남]4층 종합자료실"은 "4층 종합자료실", "[강남]서고(종합실직원문의)"는 "서고"</li>
 *   <li>자료 유형은 바깥이 알려주지 않아 자료실 이름으로 짐작한다. 짐작할 수 없으면 일반이다.</li>
 *   <li>부록이 있으면 "부록 있음"으로 적는다. 무엇이 딸렸는지는 바깥이 알려주지 않는다.</li>
 * </ul>
 * 제목과 저자는 받은 그대로 둔다. 제목에 권차가 붙어 있거나 저자에 "지음"이 붙어 있어도 떼지 않는다.
 * 규칙으로 떼다가 제목의 일부를 잘라내는 쪽이 더 나쁘기 때문이다.
 */
public final class HoldingImportRule {

	public static final String ACCESSORY_NOTE = "부록 있음";

	static final String GENERAL = "GENERAL";
	static final String CHILDREN = "CHILDREN";
	static final String REFERENCE = "REFERENCE";
	static final String RARE = "RARE";
	static final String PERIODICAL = "PERIODICAL";

	private static final int TITLE_MAX = 500;
	private static final int VOLUME_MAX = 20;
	private static final int VOLUME_TITLE_MAX = 200;
	private static final int AUTHOR_MAX = 500;
	private static final int PUBLISHER_MAX = 200;
	private static final int BARCODE_MAX = 30;
	private static final int CALL_NUMBER_MAX = 100;
	private static final int SHELF_LOCATION_MAX = 100;
	private static final int LIBRARY_CODE_MAX = 10;

	private static final Pattern YEAR = Pattern.compile("\\d{4}");
	private static final Pattern KDC = Pattern.compile("(?<!\\d)\\d{3}(?!\\d)(?:\\.\\d{1,6})?");
	private static final Pattern LIBRARY_TAG = Pattern.compile("^\\s*\\[[^\\]]*\\]\\s*");
	private static final Pattern PARENTHESIZED = Pattern.compile("\\s*\\([^)]*\\)");

	private HoldingImportRule() {
	}

	/** 이 규칙이 붙일 수 있는 자료 유형 코드. 모두 material_type 테이블에 있어야 한다 */
	public static Set<String> materialTypeCodes() {
		return Set.of(GENERAL, CHILDREN, REFERENCE, RARE, PERIODICAL);
	}

	public static HoldingImportResult convert(HoldingRecord record) {
		Objects.requireNonNull(record, "record");
		String libraryCode = clean(record.libraryCode());
		String barcode = clean(record.barcode());
		String title = clean(record.title());
		if (record.sourceBookKey() == null || libraryCode == null || barcode == null || title == null
				|| barcode.length() > BARCODE_MAX || libraryCode.length() > LIBRARY_CODE_MAX) {
			return HoldingImportResult.skipped(HoldingSkipReason.MISSING_REQUIRED_VALUE);
		}
		String rawIsbn = clean(record.isbn());
		if (rawIsbn == null) {
			return HoldingImportResult.skipped(HoldingSkipReason.NO_ISBN);
		}
		Optional<Isbn> isbn = Isbn.tryParse(rawIsbn);
		if (isbn.isEmpty()) {
			return HoldingImportResult.skipped(HoldingSkipReason.INVALID_ISBN);
		}

		String callNumber = cut(clean(record.callNumber()), CALL_NUMBER_MAX);
		String shelfLocation = shelfLocationOf(record.shelfLocation());
		return HoldingImportResult.accepted(new ImportedHolding(
				isbn.get(),
				cut(title, TITLE_MAX),
				cut(clean(record.volume()), VOLUME_MAX),
				cut(clean(record.volumeTitle()), VOLUME_TITLE_MAX),
				cut(clean(record.author()), AUTHOR_MAX),
				cut(clean(record.publisher()), PUBLISHER_MAX),
				publishedYearOf(record.publishedYear()),
				kdcOf(callNumber),
				record.sourceBookKey(),
				libraryCode,
				barcode,
				callNumber,
				shelfLocation,
				materialTypeCodeOf(shelfLocation),
				record.hasAppendix() ? ACCESSORY_NOTE : null));
	}

	/** 처음 나오는 네 자리 숫자. 없으면 null */
	static Short publishedYearOf(String raw) {
		if (raw == null) {
			return null;
		}
		Matcher matcher = YEAR.matcher(raw);
		return matcher.find() ? Short.valueOf(matcher.group()) : null;
	}

	/** 청구기호에 처음 나오는 세 자리 숫자와 소수 부분. 없으면 null */
	static String kdcOf(String callNumber) {
		if (callNumber == null) {
			return null;
		}
		Matcher matcher = KDC.matcher(callNumber);
		return matcher.find() ? matcher.group() : null;
	}

	/** 앞의 도서관 표시와 괄호 안의 안내를 뗀 자료실 이름 */
	static String shelfLocationOf(String raw) {
		String cleaned = clean(raw);
		if (cleaned == null) {
			return null;
		}
		String withoutTag = LIBRARY_TAG.matcher(cleaned).replaceFirst("");
		return cut(clean(PARENTHESIZED.matcher(withoutTag).replaceAll("")), SHELF_LOCATION_MAX);
	}

	/**
	 * 자료실 이름으로 짐작한 자료 유형.
	 * 상호대차로 내줄 수 없는 유형(참고자료, 귀중본, 연속간행물)을 먼저 본다.
	 * 내줄 수 없는 것을 내줄 수 있다고 넣는 쪽이 더 나쁘기 때문이다.
	 */
	static String materialTypeCodeOf(String shelfLocation) {
		if (shelfLocation == null) {
			return GENERAL;
		}
		if (containsAny(shelfLocation, "참고")) {
			return REFERENCE;
		}
		if (containsAny(shelfLocation, "귀중", "고서")) {
			return RARE;
		}
		if (containsAny(shelfLocation, "연속간행", "정기간행", "간행물", "잡지", "신문")) {
			return PERIODICAL;
		}
		if (containsAny(shelfLocation, "어린이", "유아", "아동")) {
			return CHILDREN;
		}
		return GENERAL;
	}

	private static boolean containsAny(String text, String... words) {
		for (String word : words) {
			if (text.contains(word)) {
				return true;
			}
		}
		return false;
	}

	/** 앞뒤 공백을 뺀다. 비어 있으면 null */
	private static String clean(String value) {
		if (value == null) {
			return null;
		}
		String stripped = value.strip();
		return stripped.isEmpty() ? null : stripped;
	}

	/** 컬럼 길이를 넘으면 잘라 넣는다. 두 칸을 차지하는 글자가 반으로 잘리지 않게 한다 */
	private static String cut(String value, int max) {
		if (value == null || value.length() <= max) {
			return value;
		}
		int end = Character.isHighSurrogate(value.charAt(max - 1)) ? max - 1 : max;
		return value.substring(0, end).strip();
	}
}
