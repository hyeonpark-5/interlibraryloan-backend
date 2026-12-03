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
import com.hyeon.interlibraryloan.domain.loanrequest.repository.LoanRequestRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.notification.entity.Notification;
import com.hyeon.interlibraryloan.domain.notification.repository.NotificationRepository;
import com.hyeon.interlibraryloan.domain.notification.type.NotificationType;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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

	private List<Notification> saved() {
		entityManager.flush();
		entityManager.clear();
		return notificationRepository.findAll();
	}

	@Test
	@DisplayName("도착 알림은 신청자의 알림함에 읽지 않은 상태로 남고, 문장에 책 제목과 도서관과 수령 기한이 들어간다")
	void arrived() {
		// when
		service.notifyArrived(patron, loanRequest.getId(), "달빛 정원의 고양이", "강남도서관",
				LocalDate.of(2098, 6, 9));

		// then
		assertThat(saved()).singleElement().satisfies(notification -> {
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
		service.notifyUnfulfillable(patron, loanRequest.getId(), "달빛 정원의 고양이");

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
		service.notifyArrived(patron, loanRequest.getId(), "가".repeat(600), "강남도서관", LocalDate.of(2098, 6, 9));

		// then
		assertThat(saved()).singleElement().satisfies(notification -> {
			assertThat(notification.getMessage()).startsWith("신청하신 「" + "가".repeat(100) + "…」 도서가");
			assertThat(notification.getMessage().length()).isLessThanOrEqualTo(Notification.MAX_MESSAGE_LENGTH);
		});
	}
}
