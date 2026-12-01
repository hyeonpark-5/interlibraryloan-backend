package com.hyeon.interlibraryloan.domain.book.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 소장 자료 받아오기 진행 기록의 규칙. DB 없이 확인한다.
 */
class HoldingImportProgressTest {

	private static HoldingImportProgress started(int pageSize) {
		return HoldingImportProgress.start(mock(Library.class), "사랑", pageSize);
	}

	@Test
	@DisplayName("처음에는 한 쪽도 받지 않았고, 다음에 받을 쪽은 1쪽이다")
	void start() {
		HoldingImportProgress progress = started(200);

		assertThat(progress.getLastPage()).isZero();
		assertThat(progress.getTotalCount()).isZero();
		assertThat(progress.isCompleted()).isFalse();
		assertThat(progress.nextPage(200)).isEqualTo(1);
		assertThat(progress.isCompletedFor(200)).isFalse();
	}

	@Test
	@DisplayName("쪽을 받을 때마다 다음 쪽이 하나씩 늘고, 다음 쪽이 없으면 다 받은 것이다")
	void recordPages() {
		HoldingImportProgress progress = started(200);

		progress.recordPage(200, 1, 450, true);
		assertThat(progress.getLastPage()).isEqualTo(1);
		assertThat(progress.getTotalCount()).isEqualTo(450);
		assertThat(progress.nextPage(200)).isEqualTo(2);
		assertThat(progress.isCompletedFor(200)).isFalse();

		progress.recordPage(200, 2, 450, true);
		progress.recordPage(200, 3, 450, false);
		assertThat(progress.getLastPage()).isEqualTo(3);
		assertThat(progress.isCompletedFor(200)).isTrue();
	}

	@Test
	@DisplayName("쪽은 순서대로만 적을 수 있다. 건너뛰거나 같은 쪽을 다시 적으면 받지 않고 기록은 그대로다")
	void pagesInOrderOnly() {
		HoldingImportProgress progress = started(200);
		progress.recordPage(200, 1, 450, true);

		assertThatThrownBy(() -> progress.recordPage(200, 3, 450, false)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> progress.recordPage(200, 1, 450, true)).isInstanceOf(IllegalArgumentException.class);
		assertThat(progress.getLastPage()).isEqualTo(1);
		assertThat(progress.isCompleted()).isFalse();
	}

	@Test
	@DisplayName("쪽 크기가 바뀌면 다 받았던 것도 처음부터 다시 받는다. 쪽 번호가 가리키는 자료가 달라지기 때문이다")
	void pageSizeChangeRestarts() {
		// given: 200건씩 3쪽으로 다 받았다
		HoldingImportProgress progress = started(200);
		progress.recordPage(200, 1, 450, true);
		progress.recordPage(200, 2, 450, true);
		progress.recordPage(200, 3, 450, false);

		// then: 500건씩으로 바꾸면 1쪽부터다
		assertThat(progress.isCompletedFor(500)).isFalse();
		assertThat(progress.nextPage(500)).isEqualTo(1);
		assertThatThrownBy(() -> progress.recordPage(500, 4, 450, false)).isInstanceOf(IllegalArgumentException.class);

		// when
		progress.recordPage(500, 1, 450, false);

		// then
		assertThat(progress.getPageSize()).isEqualTo(500);
		assertThat(progress.getLastPage()).isEqualTo(1);
		assertThat(progress.isCompletedFor(500)).isTrue();
		assertThat(progress.isCompletedFor(200)).isFalse();
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1, 1001})
	@DisplayName("쪽 크기는 1에서 1000 사이여야 한다")
	void pageSizeRange(int pageSize) {
		assertThatThrownBy(() -> started(pageSize)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> started(200).recordPage(pageSize, 1, 10, false))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("검색어가 비어 있거나 전체 건수가 음수이면 받지 않는다")
	void invalidValues() {
		assertThatThrownBy(() -> HoldingImportProgress.start(mock(Library.class), " ", 200))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> started(200).recordPage(200, 1, -1, false))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
