package com.hyeon.interlibraryloan.domain.notification.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.notification.entity.Notification;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class NotificationRepositoryTest {

	static final Instant NOW = Instant.parse("2026-12-03T01:00:00Z");

	@Autowired
	NotificationRepository notificationRepository;

	@Autowired
	LoanRequestRepository loanRequestRepository;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	BibRecordRepository bibRecordRepository;

	@Autowired
	ItemRepository itemRepository;

	@Autowired
	MaterialTypeRepository materialTypeRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Patron patron;
	Patron another;
	LoanRequest loanRequest;

	@BeforeEach
	void setUp() {
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Library jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		patron = patronRepository.save(MemberFixtures.activePatron(gangnam, "NOTI-0001"));
		another = patronRepository.save(MemberFixtures.activePatron(gangnam, "NOTI-0002"));
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9788985130691"));
		Item item = itemRepository.save(BookFixtures.availableItem(
				jeongdok, bib, materialTypeRepository.findById("GENERAL").orElseThrow(), "EMT-NOTI-1"));
		loanRequest = loanRequestRepository.save(LoanRequest.create("LR-NOTI-0001", patron, item));
	}

	private Notification saved(Patron receiver, NotificationType type, String message, Instant createdAt) {
		return notificationRepository.saveAndFlush(
				Notification.aboutLoanRequest(receiver, type, loanRequest.getId(), message, createdAt));
	}

	@Test
	@DisplayName("알림은 다시 읽어도 받는 사람, 종류, 요청, 문장이 그대로이고 처음에는 읽지 않은 상태다")
	void roundTrip() {
		// given
		Notification saved = saved(patron, NotificationType.ARRIVED, "신청하신 책이 도착했습니다", NOW);
		entityManager.clear();

		// when
		Notification found = notificationRepository.findById(saved.getId()).orElseThrow();

		// then
		assertThat(found.getPatron().getId()).isEqualTo(patron.getId());
		assertThat(found.getType()).isEqualTo(NotificationType.ARRIVED);
		assertThat(found.getLoanRequestId()).isEqualTo(loanRequest.getId());
		assertThat(found.getMessage()).isEqualTo("신청하신 책이 도착했습니다");
		assertThat(found.getCreatedAt()).isEqualTo(NOW);
		assertThat(found.isRead()).isFalse();
		assertThat(found.getReadAt()).isNull();
	}

	@Test
	@DisplayName("읽은 것으로 표시하면 읽은 시각이 남고, 다시 표시해도 처음 읽은 시각을 그대로 둔다")
	void markRead() {
		// given
		Notification saved = saved(patron, NotificationType.ARRIVED, "신청하신 책이 도착했습니다", NOW);

		// when
		saved.markRead(NOW.plusSeconds(60));
		saved.markRead(NOW.plusSeconds(120));
		entityManager.flush();
		entityManager.clear();

		// then
		Notification found = notificationRepository.findById(saved.getId()).orElseThrow();
		assertThat(found.isRead()).isTrue();
		assertThat(found.getReadAt()).isEqualTo(NOW.plusSeconds(60));
	}

	@Test
	@DisplayName("알림함은 그 이용자의 알림만 새로 온 것부터 쪽으로 나눠 준다")
	void inboxNewestFirst() {
		// given
		saved(patron, NotificationType.ARRIVED, "첫째", NOW);
		saved(patron, NotificationType.UNFULFILLABLE, "둘째", NOW.plusSeconds(60));
		saved(patron, NotificationType.ARRIVED, "셋째", NOW.plusSeconds(120));
		saved(another, NotificationType.ARRIVED, "다른 사람의 알림", NOW.plusSeconds(180));

		// when
		Page<Notification> firstPage = notificationRepository.findByPatronIdOrderByCreatedAtDescIdDesc(
				patron.getId(), PageRequest.of(0, 2));
		Page<Notification> secondPage = notificationRepository.findByPatronIdOrderByCreatedAtDescIdDesc(
				patron.getId(), PageRequest.of(1, 2));

		// then
		assertThat(firstPage.getTotalElements()).isEqualTo(3);
		assertThat(firstPage.getContent()).extracting(Notification::getMessage).containsExactly("셋째", "둘째");
		assertThat(secondPage.getContent()).extracting(Notification::getMessage).containsExactly("첫째");
	}

	@Test
	@DisplayName("읽지 않은 알림만, 그 이용자의 것만 센다")
	void unreadCount() {
		// given
		saved(patron, NotificationType.ARRIVED, "첫째", NOW);
		saved(patron, NotificationType.ARRIVED, "둘째", NOW.plusSeconds(60)).markRead(NOW.plusSeconds(90));
		saved(another, NotificationType.ARRIVED, "다른 사람의 알림", NOW);
		entityManager.flush();

		// when, then
		assertThat(notificationRepository.countByPatronIdAndReadAtIsNull(patron.getId())).isEqualTo(1);
		assertThat(notificationRepository.countByPatronIdAndReadAtIsNull(another.getId())).isEqualTo(1);
	}

	@Test
	@DisplayName("정해 두지 않은 종류의 알림은 DB가 받지 않는다")
	void unknownTypeRejected() {
		assertThatThrownBy(() -> jdbcTemplate.update(
				"insert into notification (id, patron_id, loan_request_id, type, message, created_at)"
						+ " values (nextval('notification_seq'), ?, ?, 'FAMILY_INVITE', '초대', now())",
				patron.getId(), loanRequest.getId()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("같은 이벤트로 같은 사람에게 만든 알림은 한 건만 저장된다. 받는 사람이 다르거나 이벤트 없이 만든 알림은 여러 건이어도 된다")
	void oneNotificationPerEvent() {
		// given: 이벤트 없이 만든 알림 둘과 이벤트로 만든 알림 하나
		saved(patron, NotificationType.ARRIVED, "하나", NOW);
		saved(patron, NotificationType.ARRIVED, "둘", NOW);
		UUID eventId = UUID.randomUUID();
		notificationRepository.saveAndFlush(Notification.fromLoanRequestEvent(
				patron, NotificationType.ARRIVED, loanRequest.getId(), "셋", eventId, NOW));

		// then: 같은 이벤트라도 받는 사람이 다르면 따로 남는다
		notificationRepository.saveAndFlush(Notification.fromLoanRequestEvent(
				another, NotificationType.ARRIVED, loanRequest.getId(), "셋", eventId, NOW));
		assertThat(notificationRepository.existsBySourceEventIdAndPatronId(eventId, patron.getId())).isTrue();
		assertThat(notificationRepository.existsBySourceEventIdAndPatronId(UUID.randomUUID(), patron.getId()))
				.isFalse();
		assertThatThrownBy(() -> notificationRepository.saveAndFlush(Notification.fromLoanRequestEvent(
				patron, NotificationType.ARRIVED, loanRequest.getId(), "넷", eventId, NOW)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("문장이 비었거나 500자를 넘는 알림은 만들 수 없다")
	void messageLength() {
		assertThatThrownBy(() -> Notification.aboutLoanRequest(patron, NotificationType.ARRIVED,
				loanRequest.getId(), " ", NOW)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> Notification.aboutLoanRequest(patron, NotificationType.ARRIVED,
				loanRequest.getId(), "가".repeat(501), NOW)).isInstanceOf(IllegalArgumentException.class);
		assertThat(Notification.aboutLoanRequest(patron, NotificationType.ARRIVED,
				loanRequest.getId(), "가".repeat(500), NOW).getMessage()).hasSize(500);
	}
}
