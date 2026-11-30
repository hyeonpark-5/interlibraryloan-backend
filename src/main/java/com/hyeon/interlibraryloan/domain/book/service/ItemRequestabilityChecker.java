package com.hyeon.interlibraryloan.domain.book.service;

import com.hyeon.interlibraryloan.domain.book.dto.response.BookDetail;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 보는 이용자가 자료를 상호대차로 신청할 수 있는지 알려준다.
 * <p>
 * 책 쪽은 이 인터페이스만 안다. 판단은 신청 규칙을 가진 상호대차 쪽이 구현한다.
 * 그래서 책이 상호대차를 참조하지 않고도, 화면의 "신청 불가"와 실제 신청 결과가 같은 규칙을 쓴다.
 */
public interface ItemRequestabilityChecker {

	/**
	 * @return 자료 id별 신청할 수 없는 이유. 신청할 수 있는 자료는 빈 목록이다
	 * @throws ForbiddenException 이용자가 아닌 경우
	 */
	Map<Long, List<BookDetail.BlockReason>> blockReasons(Actor actor, Collection<Item> items);
}
