package com.hyeon.interlibraryloan.domain.book.vo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 소장 자료 받아오기 계획의 규칙.
 */
class HoldingImportPlanTest {

	@Test
	@DisplayName("검색어는 앞뒤 공백을 빼고, 빈 것과 겹치는 것을 버리고, 적힌 순서를 지킨다")
	void normalizesKeywords() {
		HoldingImportPlan plan = new HoldingImportPlan(Arrays.asList(" 사랑 ", "", null, "여행", "사랑", "  "), 200, 110);

		assertThat(plan.keywords()).containsExactly("사랑", "여행");
	}

	@Test
	@DisplayName("검색어가 하나도 없으면 계획을 만들 수 없다")
	void keywordsRequired() {
		assertThatThrownBy(() -> new HoldingImportPlan(List.of(), 200, 110)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new HoldingImportPlan(null, 200, 110)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new HoldingImportPlan(List.of(" "), 200, 110))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("쪽 크기는 1에서 1000 사이, 호출 상한은 1 이상이어야 한다")
	void ranges() {
		assertThat(new HoldingImportPlan(List.of("사랑"), 1, 1).pageSize()).isEqualTo(1);
		assertThat(new HoldingImportPlan(List.of("사랑"), 1000, 1).pageSize()).isEqualTo(1000);
		assertThatThrownBy(() -> new HoldingImportPlan(List.of("사랑"), 0, 1)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new HoldingImportPlan(List.of("사랑"), 1001, 1))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new HoldingImportPlan(List.of("사랑"), 200, 0))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
