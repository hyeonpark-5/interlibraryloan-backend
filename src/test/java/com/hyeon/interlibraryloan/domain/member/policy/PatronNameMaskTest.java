package com.hyeon.interlibraryloan.domain.member.policy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 이용자 이름 가리기. 기대값은 손으로 적었다.
 */
class PatronNameMaskTest {

	@ParameterizedTest(name = "{0} → {1}")
	@CsvSource({
			"홍길동, 홍*동",
			"홍길, 홍*",
			"홍, *",
			"남궁민수, 남**수",
			"테스트이용자, 테****자",
			"Kim, K*m",
	})
	@DisplayName("첫 글자와 끝 글자만 남기고 가운데를 가린다. 두 글자면 첫 글자만 남긴다")
	void mask(String name, String expected) {
		assertThat(PatronNameMask.mask(name)).isEqualTo(expected);
	}

	@Test
	@DisplayName("앞뒤 공백은 글자로 세지 않는다")
	void trims() {
		assertThat(PatronNameMask.mask(" 홍길동 ")).isEqualTo("홍*동");
	}

	@Test
	@DisplayName("이름이 없거나 비어 있으면 그대로 돌려준다")
	void blank() {
		assertThat(PatronNameMask.mask(null)).isNull();
		assertThat(PatronNameMask.mask("")).isEmpty();
	}
}
