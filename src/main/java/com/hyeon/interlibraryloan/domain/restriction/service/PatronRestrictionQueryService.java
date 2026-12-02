package com.hyeon.interlibraryloan.domain.restriction.service;

import java.time.LocalDate;

/**
 * 이용 제한 조회. 다른 기능이 판단에 쓰는 조회라 행위자를 받지 않는다.
 */
public interface PatronRestrictionQueryService {

	/**
	 * 그날 이용자가 그 도서관에서 제한 중인가.
	 * 그 도서관에 걸린 제한과 모든 도서관에 걸린 제한을 함께 본다. 제한 첫날과 마지막 날을 포함한다.
	 */
	boolean isRestrictedAt(Long patronId, Long libraryId, LocalDate today);
}
