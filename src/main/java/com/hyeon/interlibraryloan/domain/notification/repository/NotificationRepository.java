package com.hyeon.interlibraryloan.domain.notification.repository;

import com.hyeon.interlibraryloan.domain.notification.entity.Notification;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	/** 그 이벤트로 그 이용자에게 만든 알림이 이미 있는가 */
	boolean existsBySourceEventIdAndPatronId(UUID sourceEventId, Long patronId);

	/** 이용자의 알림함 한 쪽. 새로 온 것이 먼저다 */
	Page<Notification> findByPatronIdOrderByCreatedAtDescIdDesc(Long patronId, Pageable pageable);

	/** 이용자가 아직 읽지 않은 알림의 수 */
	long countByPatronIdAndReadAtIsNull(Long patronId);

	/** 그 이용자의 알림 한 건. 남의 알림이면 비어 있다 */
	Optional<Notification> findByIdAndPatronId(Long id, Long patronId);

	/**
	 * 이용자가 읽지 않은 알림을 모두 읽은 것으로 바꾼다. 이미 읽은 알림의 읽은 시각은 그대로 둔다.
	 * 엔티티를 거치지 않고 바로 고치므로, 부르기 전에 밀린 변경을 DB에 쓰고 부른 뒤에는 읽어 둔 엔티티를 버린다.
	 *
	 * @return 바뀐 알림의 수
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update Notification n set n.readAt = :now where n.patron.id = :patronId and n.readAt is null")
	int markAllRead(Long patronId, Instant now);
}
