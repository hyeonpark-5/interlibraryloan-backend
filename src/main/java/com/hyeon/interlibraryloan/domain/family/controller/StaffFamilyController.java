package com.hyeon.interlibraryloan.domain.family.controller;

import com.hyeon.interlibraryloan.domain.family.dto.request.LinkFamilyRequest;
import com.hyeon.interlibraryloan.domain.family.dto.response.FamilyView;
import com.hyeon.interlibraryloan.domain.family.service.FamilyQueryService;
import com.hyeon.interlibraryloan.domain.family.service.FamilyService;
import com.hyeon.interlibraryloan.domain.family.service.command.LinkFamilyCommand;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사서용 가족 API. 사서가 서류(가족관계증명서와 전원의 신분증)를 확인한 뒤 가족을 묶고 푼다.
 * 가족으로 묶인 이용자는 서로의 상호대차 책을 대신 받을 수 있다.
 * <p>
 * 이용자 id는 회원증 번호로 이용자를 찾는 API에서 얻는다.
 */
@Tag(name = "사서 가족")
@RestController
@RequestMapping("/api/staff")
@RequiredArgsConstructor
public class StaffFamilyController {

	private final FamilyService familyService;
	private final FamilyQueryService familyQueryService;

	@Operation(summary = "가족으로 묶기", description = """
			이용자들을 한 가족으로 묶고, 묶인 가족 전체를 돌려준다. \\
			아무도 가족이 없으면 새 가족을 만들고, 일부가 이미 한 가족이면 나머지를 그 가족에 넣는다. \\
			서로 다른 가족에 걸쳐 있으면 409로 거절한다. 한쪽을 먼저 풀어야 한다. \\
			묶는 이용자 가운데 한 명 이상이 우리 도서관 이용자여야 한다.""")
	@PostMapping("/families")
	public FamilyView link(@Valid @RequestBody LinkFamilyRequest request, @CurrentActor Actor actor) {
		familyService.link(new LinkFamilyCommand(request.patronIds()), actor);
		return new FamilyView(familyQueryService.familyOf(request.patronIds().getFirst(), actor));
	}

	@Operation(summary = "이용자의 가족 보기",
			description = "그 이용자와 가족으로 묶인 사람들을 돌려준다. 본인도 들어 있다. 가족이 없으면 빈 목록이다.")
	@GetMapping("/patrons/{patronId}/family")
	public FamilyView family(@PathVariable Long patronId, @CurrentActor Actor actor) {
		return new FamilyView(familyQueryService.familyOf(patronId, actor));
	}

	@Operation(summary = "가족에서 빼기",
			description = "그 이용자를 가족에서 뺀다. 빼고 나서 한 명만 남으면 그 사람도 빠지고 가족이 없어진다.")
	@DeleteMapping("/patrons/{patronId}/family")
	public ResponseEntity<Void> remove(@PathVariable Long patronId, @CurrentActor Actor actor) {
		familyService.remove(patronId, actor);
		return ResponseEntity.noContent().build();
	}
}
