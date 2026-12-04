package com.hyeon.interlibraryloan.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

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
import com.hyeon.interlibraryloan.domain.loanrequest.service.AdjustableClock;
import com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.notification.dto.response.NotificationSummary;
import com.hyeon.interlibraryloan.domain.notification.entity.Notification;
import com.hyeon.interlibraryloan.domain.notification.repository.NotificationRepository;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class NotificationServiceTest {

	@Autowired
	NotificationService service;

	@Autowired
	NotificationQueryService queryService;

	@Autowired
	AdjustableClock clock;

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

	Patron patron;
	LoanRequest loanRequest;

	@BeforeEach
	void setUp() {
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Library jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		patron = patronRepository.save(MemberFixtures.activePatron(gangnam, "NOTI-SVC-1"));
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9788985130691"));
		Item item = itemRepository.save(BookFixtures.availableItem(
				jeongdok, bib, materialTypeRepository.findById("GENERAL").orElseThrow(), "EMT-NOTI-SVC-1"));
		loanRequest = loanRequestRepository.save(LoanRequest.create("LR-NOTI-SVC-1", patron, item));
	}

	@AfterEach
	void resetClock() {
		clock.reset();
	}

	private List<Notification> saved() {
		entityManager.flush();
		entityManager.clear();
		return notificationRepository.findAll();
	}

	@Test
	@DisplayName("도착 알림은 신청자의 알림함에 읽지 않은 상태로 남고, 문장에 책 제목과 도서관과 수령 기한이 들어간다")
	void arrived() {
		// when
		UUID eventId = UUID.randomUUID();
		service.notifyArrived(patron, loanRequest.getId(), "달빛 정원의 고양이", "강남도서관",
				LocalDate.of(2098, 6, 9), eventId);

		// then
		assertThat(saved()).singleElement().satisfies(notification -> {
			assertThat(notification.getSourceEventId()).isEqualTo(eventId);
			assertThat(notification.getPatron().getId()).isEqualTo(patron.getId());
			assertThat(notification.getType()).isEqualTo(NotificationType.ARRIVED);
			assertThat(notification.getLoanRequestId()).isEqualTo(loanRequest.getId());
			assertThat(notification.getMessage())
					.isEqualTo("신청하신 「달빛 정원의 고양이」 도서가 강남도서관에 도착했습니다. 6월 9일까지 찾아가 주세요.");
			assertThat(notification.getCreatedAt()).isEqualTo(FixedClockTestConfiguration.NOW);
			assertThat(notification.isRead()).isFalse();
		});
	}

	@Test
	@DisplayName("발송 불가 알림은 신청자의 알림함에 남고, 문장에 책 제목이 들어간다")
	void unfulfillable() {
		// when
		service.notifyUnfulfillable(patron, loanRequest.getId(), "달빛 정원의 고양이", UUID.randomUUID());

		// then
		assertThat(saved()).singleElement().satisfies(notification -> {
			assertThat(notification.getType()).isEqualTo(NotificationType.UNFULFILLABLE);
			assertThat(notification.getLoanRequestId()).isEqualTo(loanRequest.getId());
			assertThat(notification.getMessage()).isEqualTo("신청하신 「달빛 정원의 고양이」 도서는 보내 드릴 수 없는 것으로 확인됐습니다."
					+ " 신청을 취소하시거나 도서관의 연락을 기다려 주세요.");
		});
	}

	@Test
	@DisplayName("책 제목이 아주 길면 100자에서 자르고 말줄임표를 붙여, 문장이 길이 제한을 넘지 않게 한다")
	void longTitle() {
		// when
		service.notifyArrived(patron, loanRequest.getId(), "가".repeat(600), "강남도서관", LocalDate.of(2098, 6, 9),
				UUID.randomUUID());

		// then
		assertThat(saved()).singleElement().satisfies(notification -> {
			assertThat(notification.getMessage()).startsWith("신청하신 「" + "가".repeat(100) + "…」 도서가");
			assertThat(notification.getMessage().length()).isLessThanOrEqualTo(Notification.MAX_MESSAGE_LENGTH);
		});
	}

	@Test
	@DisplayName("같은 이벤트로 두 번 불러도 알림은 한 건만 남는다")
	void sameEventTwice() {
		// given
		UUID eventId = UUID.randomUUID();
		service.notifyUnfulfillable(patron, loanRequest.getId(), "달빛 정원의 고양이", eventId);

		// when
		service.notifyUnfulfillable(patron, loanRequest.getId(), "달빛 정원의 고양이", eventId);

		// then
		assertThat(saved()).hasSize(1);
	}

	private Notification stored(Patron receiver, String message) {
		return notificationRepository.saveAndFlush(Notification.aboutLoanRequest(receiver,
				NotificationType.ARRIVED, loanRequest.getId(), message, FixedClockTestConfiguration.NOW));
	}

	private Patron anotherPatron() {
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		return patronRepository.save(MemberFixtures.activePatron(gangnam, "NOTI-SVC-2"));
	}

	private Actor actorOf(Patron owner) {
		return Actor.patron(900_000L + owner.getId(), owner.getId(), owner.getLibrary().getId());
	}

	@Nested
	@DisplayName("알림함")
	class Inbox {

		@Test
		@DisplayName("내 알림만 새로 온 것부터 나오고, 안 읽은 수는 읽음으로 바꾸면 줄어든다")
		void myNotificationsOnly() {
			// given
			Notification first = stored(patron, "첫째");
			Notification second = notificationRepository.saveAndFlush(Notification.aboutLoanRequest(patron,
					NotificationType.UNFULFILLABLE, loanRequest.getId(), "둘째",
					FixedClockTestConfiguration.NOW.plusSeconds(60)));
			stored(anotherPatron(), "다른 사람의 알림");
			Actor me = actorOf(patron);

			// when, then
			assertThat(queryService.inbox(0, 20, me).getContent())
					.extracting(NotificationSummary::notificationId, NotificationSummary::message,
							NotificationSummary::read)
					.containsExactly(tuple(second.getId(), "둘째", false), tuple(first.getId(), "첫째", false));
			assertThat(queryService.unreadCount(me)).isEqualTo(2);

			// when
			service.markRead(first.getId(), me);
			entityManager.flush();
			entityManager.clear();

			// then
			assertThat(queryService.unreadCount(me)).isEqualTo(1);
			assertThat(queryService.inbox(0, 20, me).getContent())
					.extracting(NotificationSummary::read).containsExactly(false, true);
		}

		@Test
		@DisplayName("읽음으로 두 번 바꿔도 처음 읽은 시각이 남는다")
		void markReadTwice() {
			// given
			Notification notification = stored(patron, "첫째");
			Actor me = actorOf(patron);

			// when
			service.markRead(notification.getId(), me);
			clock.moveTo(FixedClockTestConfiguration.TODAY.plusDays(1));
			service.markRead(notification.getId(), me);
			entityManager.flush();
			entityManager.clear();

			// then
			assertThat(notificationRepository.findById(notification.getId()).orElseThrow().getReadAt())
					.isEqualTo(FixedClockTestConfiguration.NOW);
		}

		@Test
		@DisplayName("남의 알림과 없는 알림은 읽음으로 바꿀 수 없고, 둘 다 없는 알림으로 응답한다")
		void othersNotification() {
			// given
			Notification others = stored(anotherPatron(), "다른 사람의 알림");
			Actor me = actorOf(patron);

			// when, then
			assertThatThrownBy(() -> service.markRead(others.getId(), me))
					.isInstanceOfSatisfying(NotFoundException.class,
							e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND));
			assertThatThrownBy(() -> service.markRead(-1L, me)).isInstanceOf(NotFoundException.class);
			entityManager.clear();
			assertThat(notificationRepository.findById(others.getId()).orElseThrow().isRead()).isFalse();
		}

		@Test
		@DisplayName("모두 읽음은 내가 안 읽은 것만 바꾸고, 이미 읽은 것의 시각과 남의 알림은 그대로 둔다")
		void markAllRead() {
			// given: 하나는 이미 읽었다
			Notification alreadyRead = stored(patron, "첫째");
			Notification unread = stored(patron, "둘째");
			Patron other = anotherPatron();
			Notification others = stored(other, "다른 사람의 알림");
			Actor me = actorOf(patron);
			service.markRead(alreadyRead.getId(), me);
			entityManager.flush();
			clock.moveTo(FixedClockTestConfiguration.TODAY.plusDays(1));

			// when
			service.markAllRead(me);

			// then
			assertThat(queryService.unreadCount(me)).isZero();
			assertThat(notificationRepository.findById(alreadyRead.getId()).orElseThrow().getReadAt())
					.isEqualTo(FixedClockTestConfiguration.NOW);
			assertThat(notificationRepository.findById(unread.getId()).orElseThrow().getReadAt())
					.isEqualTo(clock.instant());
			assertThat(notificationRepository.findById(others.getId()).orElseThrow().isRead()).isFalse();
			assertThat(queryService.unreadCount(actorOf(other))).isEqualTo(1);
		}

		@Test
		@DisplayName("사서는 알림함을 보거나 읽음으로 바꿀 수 없다")
		void librarianForbidden() {
			Actor librarian = Actor.librarian(1L, patron.getLibrary().getId());

			assertThatThrownBy(() -> queryService.inbox(0, 20, librarian)).isInstanceOf(ForbiddenException.class);
			assertThatThrownBy(() -> queryService.unreadCount(librarian)).isInstanceOf(ForbiddenException.class);
			assertThatThrownBy(() -> service.markRead(1L, librarian)).isInstanceOf(ForbiddenException.class);
			assertThatThrownBy(() -> service.markAllRead(librarian)).isInstanceOf(ForbiddenException.class);
		}
	}
}
