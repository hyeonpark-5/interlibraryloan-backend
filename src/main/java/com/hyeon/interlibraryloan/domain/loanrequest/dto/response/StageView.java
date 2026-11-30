package com.hyeon.interlibraryloan.domain.loanrequest.dto.response;

import com.hyeon.interlibraryloan.domain.loanrequest.type.PatronStage;

/**
 * 이용자에게 보여주는 진행 단계.
 *
 * @param code  화면이 분기에 쓰는 코드
 * @param label 그대로 보여줄 수 있는 문구
 */
public record StageView(String code, String label) {

	public static StageView of(PatronStage stage) {
		return new StageView(stage.name(), stage.getLabel());
	}
}
