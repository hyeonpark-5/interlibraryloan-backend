package com.hyeon.interlibraryloan.domain.book.service;

import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportPlan;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportSummary;

/**
 * 소장 자료 받아오기. 바깥에서 도서관의 소장 자료를 받아 서지와 자료로 넣는다.
 */
public interface HoldingImportService {

	/**
	 * 모든 도서관에서 계획의 검색어로 자료를 받아 넣는다.
	 * <ul>
	 *   <li>이미 받은 쪽은 다시 받지 않고 다음 쪽부터 이어 받는다. 다 받은 조합은 부르지 않는다.</li>
	 *   <li>모든 조합의 한 쪽씩을 받은 뒤 다음 쪽으로 넘어간다. 여러 도서관이 함께 가진 책이 먼저 모인다.</li>
	 *   <li>이미 들어 있는 자료는 다시 넣지 않는다. 몇 번을 실행해도 같은 자료가 두 번 들어가지 않는다.</li>
	 *   <li>호출 상한에 닿거나, 다시 해도 소용없는 실패가 나면 멈춘다. 그때까지 넣은 것은 남는다.</li>
	 * </ul>
	 * 실패해도 예외를 던지지 않고, 멈춘 이유를 결과에 담는다.
	 */
	HoldingImportSummary run(HoldingImportPlan plan);
}
