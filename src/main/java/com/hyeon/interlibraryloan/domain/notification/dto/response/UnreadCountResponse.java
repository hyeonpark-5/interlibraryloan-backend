package com.hyeon.interlibraryloan.domain.notification.dto.response;

/**
 * 아직 읽지 않은 알림의 수. 화면의 알림 배지에 쓴다.
 */
public record UnreadCountResponse(long count) {
}
