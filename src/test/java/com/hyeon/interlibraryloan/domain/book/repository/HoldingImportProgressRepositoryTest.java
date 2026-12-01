package com.hyeon.interlibraryloan.domain.book.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.HoldingImportProgress;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 진행 기록 테이블의 저장과 DB 제약. 제약은 엔티티의 규칙을 거치지 않고 SQL로 직접 넣어 확인한다.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class HoldingImportProgressRepositoryTest {

	@Autowired
	HoldingImportProgressRepository repository;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	Library gangnam;
	Library jeongdok;

	@BeforeEach
	void setUp() {
		gangnam = libraryRepository.findByCode("MA").orElseThrow();
		jeongdok = libraryRepository.findByCode("MT").orElseThrow();
	}

	private int insert(Long libraryId, String keyword, int pageSize, int lastPage, int totalCount) {
		return jdbcTemplate.update("""
				insert into holding_import_progress
				    (id, library_id, keyword, page_size, last_page, total_count, completed, created_at, updated_at)
				values (nextval('holding_import_progress_seq'), ?, ?, ?, ?, ?, false, now(), now())
				""", libraryId, keyword, pageSize, lastPage, totalCount);
	}

	@Test
	@DisplayName("저장한 기록을 도서관과 검색어로 다시 읽는다")
	void saveAndFind() {
		// given
		HoldingImportProgress progress = HoldingImportProgress.start(gangnam, "사랑", 200);
		progress.recordPage(200, 1, 450, true);
		repository.saveAndFlush(progress);
		entityManager.clear();

		// when
		HoldingImportProgress found = repository.findByLibraryIdAndKeyword(gangnam.getId(), "사랑").orElseThrow();

		// then
		assertThat(found.getPageSize()).isEqualTo(200);
		assertThat(found.getLastPage()).isEqualTo(1);
		assertThat(found.getTotalCount()).isEqualTo(450);
		assertThat(found.isCompleted()).isFalse();
		assertThat(found.getCreatedAt()).isNotNull();
		assertThat(repository.findByLibraryIdAndKeyword(gangnam.getId(), "여행")).isEmpty();
		assertThat(repository.findByLibraryIdAndKeyword(jeongdok.getId(), "사랑")).isEmpty();
	}

	@Test
	@DisplayName("한 도서관의 한 검색어에는 기록이 하나뿐이다. 도서관이나 검색어가 다르면 따로 둔다")
	void uniquePerLibraryAndKeyword() {
		repository.saveAndFlush(HoldingImportProgress.start(gangnam, "사랑", 200));
		repository.saveAndFlush(HoldingImportProgress.start(gangnam, "여행", 200));
		repository.saveAndFlush(HoldingImportProgress.start(jeongdok, "사랑", 200));

		assertThatThrownBy(() -> repository.saveAndFlush(HoldingImportProgress.start(gangnam, "사랑", 500)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("쪽 크기 1과 1000, 받은 쪽 0은 넣을 수 있다")
	void boundaryValuesAccepted() {
		assertThat(insert(gangnam.getId(), "경계1", 1, 0, 0)).isEqualTo(1);
		assertThat(insert(gangnam.getId(), "경계2", 1000, 0, 0)).isEqualTo(1);
	}

	@ParameterizedTest(name = "쪽 크기 {0}, 받은 쪽 {1}, 전체 건수 {2}")
	@CsvSource({"0, 0, 0", "1001, 0, 0", "200, -1, 0", "200, 0, -1"})
	@DisplayName("쪽 크기가 1에서 1000을 벗어나거나, 받은 쪽이나 전체 건수가 음수이면 DB가 받지 않는다")
	void checkConstraints(int pageSize, int lastPage, int totalCount) {
		assertThatThrownBy(() -> insert(gangnam.getId(), "제약", pageSize, lastPage, totalCount))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("없는 도서관의 기록은 DB가 받지 않는다")
	void libraryForeignKey() {
		assertThatThrownBy(() -> insert(-1L, "사랑", 200, 0, 0)).isInstanceOf(DataIntegrityViolationException.class);
	}
}
