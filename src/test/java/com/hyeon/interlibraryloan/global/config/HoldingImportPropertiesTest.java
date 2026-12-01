package com.hyeon.interlibraryloan.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportPlan;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.config.HoldingApiProperties;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * application.yaml의 소장 자료 받아오기 설정이 제대로 읽히는지 본다.
 * 설정 항목 이름을 잘못 적으면 실행할 때가 아니라 여기서 먼저 걸린다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class HoldingImportPropertiesTest {

	@Autowired
	HoldingImportProperties importProperties;

	@Autowired
	HoldingApiProperties apiProperties;

	@Test
	@DisplayName("받아오기 설정은 검색어 다섯 개, 한 쪽 1000건, 한 번 실행에 110번까지다. 도서관 22곳의 한 바퀴다")
	void holdingImport() {
		HoldingImportPlan plan = importProperties.toPlan();

		assertThat(plan.keywords()).containsExactly("사랑", "여행", "역사", "과학", "이야기");
		assertThat(plan.pageSize()).isEqualTo(1000);
		assertThat(plan.maxCalls()).isEqualTo(22 * plan.keywords().size());
	}

	@Test
	@DisplayName("바깥 호출 설정은 타임아웃과 재시도, 서킷 브레이커, 호출 속도를 모두 갖추고 있다")
	void holdingApi() {
		assertThat(apiProperties.baseUrl()).isEqualTo("https://apis.data.go.kr/7010000/lib");
		assertThat(apiProperties.connectTimeout()).isEqualTo(Duration.ofSeconds(3));
		assertThat(apiProperties.readTimeout()).isEqualTo(Duration.ofSeconds(30));
		// 바깥이 정한 한도는 초당 30건이다
		assertThat(apiProperties.callsPerSecond()).isBetween(1, 30);
		assertThat(apiProperties.retry().maxAttempts()).isEqualTo(3);
		assertThat(apiProperties.retry().firstWait()).isEqualTo(Duration.ofSeconds(1));
		assertThat(apiProperties.circuitBreaker().windowSize()).isEqualTo(10);
		assertThat(apiProperties.circuitBreaker().minimumCalls()).isEqualTo(5);
		assertThat(apiProperties.circuitBreaker().failureRatePercent()).isEqualTo(50);
		assertThat(apiProperties.circuitBreaker().openFor()).isEqualTo(Duration.ofSeconds(60));
	}
}
