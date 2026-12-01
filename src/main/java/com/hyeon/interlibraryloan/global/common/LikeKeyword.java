package com.hyeon.interlibraryloan.global.common;

/**
 * LIKE 검색에 넣을 검색어 다듬기.
 */
public final class LikeKeyword {

	private LikeKeyword() {
	}

	/**
	 * 검색어에 든 %, _, \가 LIKE의 특수 문자로 쓰이지 않게 앞에 \를 붙인다.
	 * 쿼리 쪽은 {@code escape '\'}를 함께 적어야 한다.
	 */
	public static String escape(String keyword) {
		return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}
