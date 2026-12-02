package com.hyeon.interlibraryloan.domain.member.controller;

import com.hyeon.interlibraryloan.domain.member.dto.response.StaffPatronSummary;
import com.hyeon.interlibraryloan.domain.member.service.StaffPatronQueryService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사서용 이용자 찾기 API. 데스크에서 회원증을 보고 이용자를 찾는 출발점이다.
 * 찾은 이용자 id로 가족을 묶거나 가족을 본다.
 */
@Tag(name = "사서 이용자 찾기")
@RestController
@RequestMapping("/api/staff/patrons")
@RequiredArgsConstructor
public class StaffPatronController {

	private final StaffPatronQueryService staffPatronQueryService;

	@Operation(summary = "회원증 번호로 이용자 찾기", description = """
			회원증 번호는 도서관 안에서만 유일해서 도서관과 함께 찾는다. \\
			libraryId를 주지 않으면 우리 도서관에서 찾는다. \\
			우리 도서관 이용자가 아니면 이름을 가려서 돌려준다.""")
	@GetMapping
	public StaffPatronSummary find(@RequestParam(required = false) Long libraryId,
			@RequestParam(required = false) String cardNumber, @CurrentActor Actor actor) {
		return staffPatronQueryService.findByCardNumber(libraryId, cardNumber, actor);
	}
}
