package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.PatronHomeResponse;
import com.hyeon.interlibraryloan.domain.loanrequest.service.PatronHomeService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 이용자 홈 화면 API.
 */
@Tag(name = "이용자 홈")
@RestController
@RequiredArgsConstructor
public class PatronHomeController {

	private final PatronHomeService patronHomeService;

	@Operation(summary = "홈 화면",
			description = "이용 제한, 반납하지 않은 연체, 신청 한도, 단계별 건수, 가장 급한 한 건, 소속 도서관의 오늘 사정을 한 번에 돌려준다.")
	@GetMapping("/api/patron/home")
	public PatronHomeResponse home(@CurrentActor Actor actor) {
		return patronHomeService.home(actor);
	}
}
