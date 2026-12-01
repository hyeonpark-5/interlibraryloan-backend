package com.hyeon.interlibraryloan.global.config;

import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportPlan;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 소장 자료 받아오기 설정. application.yaml의 holding-import 항목에서 읽는다. load 프로필로 실행할 때 쓴다.
 *
 * @param keywords        제목 검색어. 도서관마다 이 검색어들로 받는다
 * @param pageSize        한 쪽에 받는 건수. 바깥은 1000건까지 준다
 * @param maxCallsPerRun  한 번 실행에서 바깥을 부르는 횟수의 상한. 하루 호출 한도는 1000번이다
 */
@ConfigurationProperties("holding-import")
public record HoldingImportProperties(List<String> keywords, int pageSize, int maxCallsPerRun) {

	public HoldingImportPlan toPlan() {
		return new HoldingImportPlan(keywords, pageSize, maxCallsPerRun);
	}
}
