package com.hyeon.interlibraryloan.domain.member.controller;

import com.hyeon.interlibraryloan.domain.member.dto.response.MyInfoResponse;
import com.hyeon.interlibraryloan.domain.member.service.MyInfoService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 정보 API. 이용자와 사서가 함께 쓴다.
 */
@Tag(name = "내 정보")
@RestController
@RequiredArgsConstructor
public class MeController {

	private final MyInfoService myInfoService;

	@Operation(summary = "내 정보", description = "지금 요청한 사람이 이용자인지 사서인지, 이름과 도서관이 무엇인지 돌려준다.")
	@GetMapping("/api/me")
	public MyInfoResponse me(@CurrentActor Actor actor) {
		return myInfoService.myInfo(actor);
	}
}
