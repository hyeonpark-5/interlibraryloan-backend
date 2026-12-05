package com.hyeon.interlibraryloan.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEvent;
import com.hyeon.interlibraryloan.domain.loanrequest.event.LoanRequestEventType;
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.notification.entity.Notification;
import com.hyeon.interlibraryloan.domain.notification.repository.NotificationRepository;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * 이벤트 하나를 받았을 때 남는 알림. Kafka를 거치지 않고 받은 뒤의 일만 본다.
 */
@SpringBootTest
@Transactional
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class LoanRequestNotificationServiceTest {

	@Autowired
	LoanRequestNotificationService service;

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
	String bookTitle;

	@BeforeEach
	void setUp() {
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Library jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		patron = patronRepository.save(MemberFixtures.activePatron(gangnam, "NOTI-EVT-1"));
		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord("9788985130691"));
		bookTitle = bib.getTitle();
		Item item = itemRepository.save(BookFixtures.availableItem(
				jeongdok, bib, materialTypeRepository.findById("GENERAL").orElseThrow(), "EMT-NOTI-EVT-1"));
		loanRequest = loanRequestRepository.save(LoanRequest.create("LR-NOTI-EVT-1", patron, item));
		entityManager.flush();
		entityManager.clear();
	}

	private LoanRequestEvent unfulfillableEventOf(Long loanRequestId) {
		return LoanRequestEvent.of(LoanRequestEventType.MARKED_UNFULFILLABLE, loanRequestId,
				FixedClockTestConfiguration.NOW);
	}

	private List<Notification> saved() {
		entityManager.flush();
		entityManager.clear();
		return notificationRepository.findAll();
	}

	@Test
	@DisplayName("이벤트를 받으면 요청을 읽어 신청자에게 알림을 남긴다. 어느 이벤트에서 나온 알림인지도 남긴다")
	void notifiesRequester() {
		// given
		LoanRequestEvent event = unfulfillableEventOf(loanRequest.getId());

		// when
		service.notifyOf(event);

		// then
		assertThat(saved()).singleElement().satisfies(notification -> {
			assertThat(notification.getPatron().getId()).isEqualTo(patron.getId());
			assertThat(notification.getLoanRequestId()).isEqualTo(loanRequest.getId());
			assertThat(notification.getType()).isEqualTo(NotificationType.UNFULFILLABLE);
			assertThat(notification.getMessage()).contains(bookTitle);
			assertThat(notification.getSourceEventId()).isEqualTo(event.eventId());
		});
	}

	@Test
	@DisplayName("같은 이벤트를 두 번 받아도 알림은 한 건만 남는다")
	void sameEventTwice() {
		// given
		LoanRequestEvent event = unfulfillableEventOf(loanRequest.getId());
		service.notifyOf(event);

		// when
		service.notifyOf(event);

		// then
		assertThat(saved()).hasSize(1);
	}

	@Test
	@DisplayName("이벤트 여러 개를 한 번에 넘기면 알림이 하나씩 남는다. 같은 이벤트가 섞여 있어도 한 건이고, 요청이 없는 이벤트는 넘어간다")
	void manyAtOnce() {
		// given
		LoanRequestEvent first = unfulfillableEventOf(loanRequest.getId());
		LoanRequestEvent second = unfulfillableEventOf(loanRequest.getId());

		// when
		service.notifyAll(List.of(first, second, first, unfulfillableEventOf(Long.MAX_VALUE)));

		// then
		assertThat(saved()).extracting(Notification::getSourceEventId)
				.containsExactlyInAnyOrder(first.eventId(), second.eventId());
	}

	@Test
	@DisplayName("이벤트가 가리키는 요청이 없으면 아무것도 남기지 않고 넘어간다")
	void unknownRequest() {
		// when
		service.notifyOf(unfulfillableEventOf(Long.MAX_VALUE));

		// then
		assertThat(saved()).isEmpty();
	}
}
