package com.hyeon.interlibraryloan.domain.book.entity;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 소장 자료 받아오기 진행 기록. 한 도서관에서 한 검색어로 어디까지 받아 넣었는지다.
 * <p>
 * 바깥 API는 하루 호출 수가 정해져 있다. 이미 받은 쪽을 다시 부르지 않고 다음 쪽부터 이어 받으려고 적어 둔다.
 */
@Getter
@Entity
@Table(name = "holding_import_progress")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HoldingImportProgress extends BaseTimeEntity {

	public static final int MAX_PAGE_SIZE = 1000;

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "holding_import_progress_seq")
	@SequenceGenerator(name = "holding_import_progress_seq", sequenceName = "holding_import_progress_seq",
			allocationSize = 50)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "library_id", nullable = false)
	private Library library;

	/** 제목 검색어 */
	@Column(name = "keyword", nullable = false, length = 100)
	private String keyword;

	/** 한 쪽에 받은 건수. 쪽 번호는 이 건수를 기준으로 한 것이다 */
	@Column(name = "page_size", nullable = false)
	private int pageSize;

	/** 마지막으로 받아서 넣은 쪽. 아직 받지 않았으면 0 */
	@Column(name = "last_page", nullable = false)
	private int lastPage;

	/** 바깥이 알려준, 조건에 맞는 전체 건수 */
	@Column(name = "total_count", nullable = false)
	private int totalCount;

	/** 끝까지 다 받았는가 */
	@Column(name = "completed", nullable = false)
	private boolean completed;

	private HoldingImportProgress(Library library, String keyword, int pageSize) {
		this.library = Objects.requireNonNull(library, "library");
		if (keyword == null || keyword.isBlank()) {
			throw new IllegalArgumentException("keyword는 비어 있을 수 없습니다");
		}
		this.keyword = keyword;
		this.pageSize = requirePageSize(pageSize);
		this.lastPage = 0;
		this.totalCount = 0;
		this.completed = false;
	}

	/** 아직 한 쪽도 받지 않은 기록을 만든다 */
	public static HoldingImportProgress start(Library library, String keyword, int pageSize) {
		return new HoldingImportProgress(library, keyword, pageSize);
	}

	/** 이 쪽 크기로 다음에 받을 쪽. 쪽 크기가 바뀌었으면 처음부터 다시 받는다 */
	public int nextPage(int pageSize) {
		return this.pageSize == pageSize ? lastPage + 1 : 1;
	}

	/** 이 쪽 크기로 더 받을 것이 없는가 */
	public boolean isCompletedFor(int pageSize) {
		return completed && this.pageSize == pageSize;
	}

	/**
	 * 한 쪽을 받아 넣었다고 적는다. 쪽은 순서대로만 받는다.
	 * 쪽 크기가 바뀌었으면 처음부터 다시 세므로 1쪽이어야 한다.
	 *
	 * @param hasNext 다음 쪽이 남아 있는가
	 * @throws IllegalArgumentException 순서에 맞지 않는 쪽인 경우
	 */
	public void recordPage(int pageSize, int page, int totalCount, boolean hasNext) {
		requirePageSize(pageSize);
		if (page != nextPage(pageSize)) {
			throw new IllegalArgumentException(
					"다음에 받을 쪽은 " + nextPage(pageSize) + "쪽인데 " + page + "쪽을 적으려 했습니다");
		}
		if (totalCount < 0) {
			throw new IllegalArgumentException("totalCount는 0 이상이어야 합니다");
		}
		this.pageSize = pageSize;
		this.lastPage = page;
		this.totalCount = totalCount;
		this.completed = !hasNext;
	}

	private static int requirePageSize(int pageSize) {
		if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
			throw new IllegalArgumentException("pageSize는 1에서 " + MAX_PAGE_SIZE + " 사이여야 합니다");
		}
		return pageSize;
	}
}
