package com.hyeon.interlibraryloan.domain.book.service;

import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportSummary;
import com.hyeon.interlibraryloan.global.config.HoldingImportProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * load 프로필로 실행하면 소장 자료를 받아 넣고 끝난다.
 * application-load.yaml이 웹 서버를 띄우지 않게 해서, 넣은 뒤 앱이 종료된다.
 * 여러 번 실행해도 된다. 이미 받은 쪽은 다시 받지 않고 이어서 받는다.
 */
@Slf4j
@Component
@Profile("load")
@RequiredArgsConstructor
public class HoldingImportRunner implements ApplicationRunner {

	private final HoldingImportService holdingImportService;
	private final HoldingImportProperties properties;

	@Override
	public void run(ApplicationArguments args) {
		log.info("소장 자료를 받아옵니다. 검색어 {}, 한 쪽 {}건, 호출 상한 {}번", properties.keywords(),
				properties.pageSize(), properties.maxCallsPerRun());

		HoldingImportSummary summary = holdingImportService.run(properties.toPlan());

		log.info("끝났습니다. {}", summary.stopReason().getDescription());
		log.info("바깥 호출 {}번, 받아온 자료 {}건", summary.calls(), summary.fetched());
		log.info("걸린 시간: 받아오기 {}초, DB에 넣기 {}초", summary.fetchTime().toSeconds(),
				summary.writeTime().toSeconds());
		log.info("새로 넣은 서지 {}건, 자료 {}건", summary.insertedBooks(), summary.insertedItems());
		log.info("이미 들어 있어 넣지 않은 자료 {}건", summary.alreadyPresent());
		summary.skipped().forEach((reason, count) ->
				log.info("건너뛴 자료 {}건: {}", count, reason.getDescription()));
		if (summary.failedTargets() > 0) {
			log.info("잠깐의 오류로 넘어간 도서관과 검색어 조합 {}개", summary.failedTargets());
		}
	}
}
