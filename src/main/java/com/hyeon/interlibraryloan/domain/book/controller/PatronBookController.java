package com.hyeon.interlibraryloan.domain.book.controller;

import com.hyeon.interlibraryloan.domain.book.dto.response.BookDetail;
import com.hyeon.interlibraryloan.domain.book.dto.response.BookSummary;
import com.hyeon.interlibraryloan.domain.book.service.BookQueryService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import com.hyeon.interlibraryloan.global.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 이용자용 책 찾기 API. 책을 찾고, 그 책을 가진 도서관의 자료 가운데 하나를 골라 신청으로 넘어간다.
 */
@Tag(name = "이용자 책 찾기")
@RestController
@RequestMapping("/api/patron/books")
@RequiredArgsConstructor
public class PatronBookController {

	private final BookQueryService bookQueryService;

	@Operation(summary = "책 검색", description = "제목이나 저자에 검색어가 들어 있는 책을 찾는다. 검색어는 두 글자 이상이다.")
	@GetMapping
	public PageResponse<BookSummary> search(
			@RequestParam String keyword,
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "쪽 번호는 0부터입니다") int page,
			@RequestParam(defaultValue = "20") @Min(value = 1, message = "한 쪽은 1건부터입니다")
			@Max(value = 100, message = "한 쪽은 100건까지입니다") int size,
			@CurrentActor Actor actor) {
		return PageResponse.from(bookQueryService.search(keyword, page, size));
	}

	@Operation(summary = "책 상세와 소장 자료",
			description = "그 책을 가진 도서관의 자료 목록을 돌려준다. 자료마다 지금 내가 신청할 수 있는지와, 안 되면 그 이유가 나온다.")
	@GetMapping("/{bibRecordId}")
	public BookDetail detail(@PathVariable Long bibRecordId, @CurrentActor Actor actor) {
		return bookQueryService.detail(bibRecordId, actor);
	}
}
