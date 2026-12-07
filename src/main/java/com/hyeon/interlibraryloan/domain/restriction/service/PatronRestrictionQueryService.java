package com.hyeon.interlibraryloan.domain.restriction.service;

import com.hyeon.interlibraryloan.domain.restriction.vo.ActiveRestriction;
import java.time.LocalDate;
import java.util.List;

/**
 * 이용 제한 조회. 다른 기능이 판단에 쓰는 조회라 행위자를 받지 않는다.
 */
public interface PatronRestrictionQueryService {

	/**
	 * 그날 이용자가 그 도서관에 걸린 제한을 받고 있는가. 제한 첫날과 마지막 날을 포함한다.
	 * 모든 도서관에 걸린 제한은 보지 않는다. 안내 문구가 달라서 따로 묻는다.
	 */
	boolean isRestrictedAt(Long patronId, Long libraryId, LocalDate today);

	/**
	 * 그날 이용자가 미수령 제한을 받고 있는가. 모든 도서관에 걸린다. 제한 첫날과 마지막 날을 포함한다.
	 */
	boolean isRestrictedForUnclaimed(Long patronId, LocalDate today);

	/**
	 * 그날 이용자가 그 도서관의 책을 다른 사람 대신 받을 수 없는가.
	 * 미수령 제한 중이거나 그 도서관에 걸린 제한을 받고 있으면 받을 수 없다.
	 *
	 * @param lendingLibraryId 받으려는 책을 가진 도서관
	 */
	boolean isRestrictedFromReceiving(Long patronId, Long lendingLibraryId, LocalDate today);

	/**
	 * 그날 이용자에게 걸려 있는 제한 모두. 제한 첫날과 마지막 날을 포함한다. 먼저 풀리는 것부터 나온다.
	 * 반납하지 않은 연체는 여기에 없다. 연체 제한은 반납할 때 생긴다.
	 */
	List<ActiveRestriction> activeRestrictions(Long patronId, LocalDate today);
}
