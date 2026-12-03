package com.hyeon.interlibraryloan.domain.notification.repository;

import com.hyeon.interlibraryloan.domain.notification.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	/** 이용자의 알림함 한 쪽. 새로 온 것이 먼저다 */
	Page<Notification> findByPatronIdOrderByCreatedAtDescIdDesc(Long patronId, Pageable pageable);

	/** 이용자가 아직 읽지 않은 알림의 수 */
	long countByPatronIdAndReadAtIsNull(Long patronId);
}
