package com.hyeon.interlibraryloan.seed.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.book.domain.entity.BibRecord;
import com.hyeon.interlibraryloan.book.domain.entity.Item;
import com.hyeon.interlibraryloan.book.domain.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.book.domain.repository.ItemRepository;
import com.hyeon.interlibraryloan.book.domain.type.ItemStatus;
import com.hyeon.interlibraryloan.library.domain.entity.Library;
import com.hyeon.interlibraryloan.library.domain.repository.LibraryRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * 시험용 책을 실제 DB에 넣는다. 테스트가 끝나면 롤백되어 다른 테스트에 영향을 주지 않는다.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class SampleBookSeederTest {

	@Autowired
	SyntheticDataSeeder seeder;

	@Autowired
	BibRecordRepository bibRecordRepository;

	@Autowired
	ItemRepository itemRepository;

	@Autowired
	LibraryRepository libraryRepository;

	@Test
	@DisplayName("책이 없는 DB에 서지 12건과 소장 자료 36권을 넣는다")
	void seedSampleBooks() {
		// when
		SampleBookSeedResult result = seeder.seedSampleBooks();

		// then
		assertThat(result).isEqualTo(SampleBookSeedResult.created(12, 36));
		assertThat(bibRecordRepository.count()).isEqualTo(12);
		assertThat(itemRepository.count()).isEqualTo(36);

		// 1번 책은 코드 순서로 첫 도서관인 강남도서관(MA)에 있다
		BibRecord first = bibRecordRepository.findByIsbn13("9791199990012").orElseThrow();
		assertThat(first.getTitle()).isEqualTo("합성 도서 01");
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Item item = itemRepository.findByLibraryIdAndBarcode(gangnam.getId(), "SMP-MA-01").orElseThrow();
		assertThat(item.getBibRecord().getId()).isEqualTo(first.getId());
		assertThat(item.getStatus()).isEqualTo(ItemStatus.AVAILABLE);
		assertThat(item.isInterlibraryLendable()).isTrue();
		assertThat(item.hasAccessory()).isFalse();
	}

	@Test
	@DisplayName("일반 자료는 바로 신청할 수 있는 상태이고, 참고자료는 상호대차로 내줄 수 없다")
	void eligibility() {
		// given
		seeder.seedSampleBooks();
		LocalDate today = LocalDate.parse("2026-11-30");

		// then
		assertThat(itemRepository.findAll()).allSatisfy(item -> {
			boolean reference = item.getMaterialType().getCode().equals("REFERENCE");
			assertThat(item.isInterlibraryEligible(0, today)).isEqualTo(!reference);
		});
	}

	@Test
	@DisplayName("이미 책이 있으면 아무것도 넣지 않는다")
	void skipWhenBooksExist() {
		// given
		seeder.seedSampleBooks();

		// when
		SampleBookSeedResult second = seeder.seedSampleBooks();

		// then
		assertThat(second.skipped()).isTrue();
		assertThat(bibRecordRepository.count()).isEqualTo(12);
		assertThat(itemRepository.count()).isEqualTo(36);
	}

	@Test
	@DisplayName("계정이 이미 있어도 책은 따로 넣는다")
	void independentOfAccounts() {
		// given: 직원과 이용자를 먼저 넣은 DB
		seeder.seed();
		assertThat(seeder.seed().skipped()).isTrue();

		// when
		SampleBookSeedResult result = seeder.seedSampleBooks();

		// then
		assertThat(result).isEqualTo(SampleBookSeedResult.created(12, 36));
	}
}
