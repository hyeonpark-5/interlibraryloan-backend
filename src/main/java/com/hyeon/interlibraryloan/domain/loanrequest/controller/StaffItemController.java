package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import com.hyeon.interlibraryloan.domain.loanrequest.dto.request.StaffItemSearch;
import com.hyeon.interlibraryloan.domain.loanrequest.dto.response.StaffItemSummary;
import com.hyeon.interlibraryloan.domain.loanrequest.service.StaffItemQueryService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import com.hyeon.interlibraryloan.global.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사서용 자료 찾기 API. 데스크에서 책을 스캔해 그 책에 걸린 상호대차 요청을 찾는 출발점이다.
 * 찾은 요청 id로 {@link StaffLoanRequestQueryController}의 상세를 열면 할 수 있는 행동이 나온다.
 */
@Tag(name = "사서 자료 찾기")
@RestController
@RequestMapping("/api/staff/items")
@RequiredArgsConstructor
public class StaffItemController {

	private final StaffItemQueryService staffItemQueryService;

	@Operation(summary = "자료 찾기", description = """
			barcode를 주면 모든 도서관의 자료에서 그 등록번호를 찾는다. 다른 도서관 책을 반납받을 때 쓴다. \\
			keyword를 주면 우리 도서관의 자료를 제목이나 저자로 찾는다. \\
			자료마다 진행 중인 상호대차 요청이 있으면 함께 나온다.""")
	@GetMapping
	public PageResponse<StaffItemSummary> search(
			StaffItemSearch search,
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "쪽 번호는 0부터입니다") int page,
			@RequestParam(defaultValue = "20") @Min(value = 1, message = "한 쪽은 1건부터입니다")
			@Max(value = 100, message = "한 쪽은 100건까지입니다") int size,
			@CurrentActor Actor actor) {
		return PageResponse.from(staffItemQueryService.search(search, page, size, actor));
	}
}
