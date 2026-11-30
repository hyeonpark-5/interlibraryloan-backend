package com.hyeon.interlibraryloan.member.domain.policy;

/**
 * 이용자 이름 가리기. 이름을 다 알 필요가 없는 사람에게 보여줄 때 쓴다.
 * <p>
 * 첫 글자와 끝 글자만 남기고 가운데를 가린다. 두 글자면 첫 글자만 남긴다.
 * 예) 홍길동 → 홍*동, 홍길 → 홍*, 남궁민수 → 남**수
 */
public final class PatronNameMask {

	private static final String MASK = "*";

	private PatronNameMask() {
	}

	public static String mask(String name) {
		if (name == null || name.isBlank()) {
			return name;
		}
		String trimmed = name.strip();
		int[] letters = trimmed.codePoints().toArray();
		if (letters.length == 1) {
			return MASK;
		}
		String first = new String(letters, 0, 1);
		if (letters.length == 2) {
			return first + MASK;
		}
		String last = new String(letters, letters.length - 1, 1);
		return first + MASK.repeat(letters.length - 2) + last;
	}
}
