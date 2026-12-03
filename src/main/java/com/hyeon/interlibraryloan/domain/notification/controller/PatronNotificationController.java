package com.hyeon.interlibraryloan.domain.notification.controller;

import com.hyeon.interlibraryloan.domain.notification.dto.response.NotificationSummary;
import com.hyeon.interlibraryloan.domain.notification.dto.response.UnreadCountResponse;
import com.hyeon.interlibraryloan.domain.notification.service.NotificationQueryService;
import com.hyeon.interlibraryloan.domain.notification.service.NotificationService;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.CurrentActor;
import com.hyeon.interlibraryloan.global.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 이용자용 알림함 API. 내 알림 보기와 읽음 처리.
 * <p>
 * 읽음 처리는 몇 번을 불러도 결과가 같은 일이라 PUT으로 받는다.
 */
@Tag(name = "이용자 알림함")
@RestController
@RequestMapping("/api/patron/notifications")
@RequiredArgsConstructor
public class PatronNotificationController {

	private final NotificationQueryService notificationQueryService;
	private final NotificationService notificationService;

	@Operation(summary = "내 알림함", description = "새로 온 알림부터 보여준다.")
	@GetMapping
	public PageResponse<NotificationSummary> inbox(
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "쪽 번호는 0부터입니다") int page,
			@RequestParam(defaultValue = "20") @Min(value = 1, message = "한 쪽은 1건부터입니다")
			@Max(value = 100, message = "한 쪽은 100건까지입니다") int size,
			@CurrentActor Actor actor) {
		return PageResponse.from(notificationQueryService.inbox(page, size, actor));
	}

	@Operation(summary = "안 읽은 알림 수", description = "화면의 알림 배지에 쓴다.")
	@GetMapping("/unread-count")
	public UnreadCountResponse unreadCount(@CurrentActor Actor actor) {
		return new UnreadCountResponse(notificationQueryService.unreadCount(actor));
	}

	@Operation(summary = "알림 하나를 읽음으로", description = "이미 읽은 알림이어도 204다. 남의 알림은 없는 것으로 응답한다.")
	@PutMapping("/{notificationId}/read")
	public ResponseEntity<Void> markRead(@PathVariable Long notificationId, @CurrentActor Actor actor) {
		notificationService.markRead(notificationId, actor);
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "내 알림을 모두 읽음으로", description = "읽지 않은 알림이 없어도 204다.")
	@PutMapping("/read")
	public ResponseEntity<Void> markAllRead(@CurrentActor Actor actor) {
		notificationService.markAllRead(actor);
		return ResponseEntity.noContent().build();
	}
}
