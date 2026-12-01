package com.hyeon.interlibraryloan.domain.book.service;

import com.hyeon.interlibraryloan.domain.book.entity.HoldingImportProgress;
import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException;
import com.hyeon.interlibraryloan.domain.book.repository.HoldingImportProgressRepository;
import com.hyeon.interlibraryloan.domain.book.type.HoldingSkipReason;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportPlan;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportSummary;
import com.hyeon.interlibraryloan.domain.book.vo.HoldingImportSummary.StopReason;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingPage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * {@link HoldingImportService} 구현.
 * <p>
 * 이 클래스에는 트랜잭션을 걸지 않는다. 실행 전체를 한 트랜잭션으로 묶으면 중간에 멈췄을 때 넣은 것이 모두 사라지고,
 * 바깥의 응답을 기다리는 동안 DB 연결을 붙잡게 된다. 한 쪽을 넣는 일만 {@link HoldingPageWriter}가 트랜잭션으로 묶는다.
 * <p>
 * 도서관과 검색어의 조합을 한 바퀴씩 돈다. 한 바퀴에 조합마다 한 쪽씩 받고, 한 바퀴에서 한 쪽도 받지 못하면 끝낸다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HoldingImportServiceImpl implements HoldingImportService {

	/** 이만큼 부를 때마다 진행 상황을 로그에 남긴다 */
	private static final int LOG_EVERY_CALLS = 10;

	private final HoldingSource holdingSource;
	private final HoldingPageWriter pageWriter;
	private final LibraryRepository libraryRepository;
	private final HoldingImportProgressRepository progressRepository;

	/** 받아올 대상 하나. 한 도서관의 한 검색어 */
	private record Target(Library library, String keyword) {
	}

	@Override
	public HoldingImportSummary run(HoldingImportPlan plan) {
		Objects.requireNonNull(plan, "plan");
		List<Target> targets = targetsOf(plan);
		Totals totals = new Totals();
		// 잠깐의 오류로 이번 실행에서는 넘어가기로 한 조합. 같은 실행 안에서 다시 두드리지 않는다
		Set<Target> failed = new HashSet<>();

		StopReason stopReason = null;
		boolean fetchedInRound = true;
		while (stopReason == null && fetchedInRound) {
			fetchedInRound = false;
			for (Target target : targets) {
				if (failed.contains(target)) {
					continue;
				}
				Optional<HoldingImportProgress> progress = progressRepository
						.findByLibraryIdAndKeyword(target.library().getId(), target.keyword());
				if (progress.map(p -> p.isCompletedFor(plan.pageSize())).orElse(false)) {
					continue;
				}
				if (totals.calls >= plan.maxCalls()) {
					stopReason = StopReason.CALL_LIMIT_REACHED;
					break;
				}
				int pageNo = progress.map(p -> p.nextPage(plan.pageSize())).orElse(1);

				HoldingPage page;
				totals.calls++;
				long fetchStarted = System.nanoTime();
				try {
					page = holdingSource.fetch(target.library().getCode(), target.keyword(), pageNo, plan.pageSize());
				} catch (HoldingSourceException e) {
					totals.fetchNanos += System.nanoTime() - fetchStarted;
					log.warn("받아오지 못했습니다. 도서관 {}, 검색어 {}, {}쪽: {}", target.library().getCode(),
							target.keyword(), pageNo, e.getMessage());
					if (e.getReason() == HoldingSourceException.Reason.TEMPORARY) {
						failed.add(target);
						continue;
					}
					stopReason = stopReasonOf(e.getReason());
					break;
				}
				totals.fetchNanos += System.nanoTime() - fetchStarted;
				long writeStarted = System.nanoTime();
				totals.add(pageWriter.write(target.library(), target.keyword(), plan.pageSize(), pageNo, page));
				totals.writeNanos += System.nanoTime() - writeStarted;
				fetchedInRound = true;
				if (totals.calls % LOG_EVERY_CALLS == 0) {
					log.info("진행 중입니다. 호출 {}번, 받아온 자료 {}건, 넣은 자료 {}건 (받아오기 {}초, 넣기 {}초)",
							totals.calls, totals.fetched, totals.insertedItems,
							Duration.ofNanos(totals.fetchNanos).toSeconds(),
							Duration.ofNanos(totals.writeNanos).toSeconds());
				}
			}
		}
		if (stopReason == null) {
			stopReason = failed.isEmpty() ? StopReason.ALL_FETCHED : StopReason.SOME_TARGETS_FAILED;
		}
		return totals.toSummary(failed.size(), stopReason);
	}

	/** 도서관 코드 순서, 그 안에서 계획에 적힌 검색어 순서 */
	private List<Target> targetsOf(HoldingImportPlan plan) {
		List<Target> targets = new ArrayList<>();
		libraryRepository.findAll().stream()
				.sorted(Comparator.comparing(Library::getCode))
				.forEach(library -> plan.keywords().forEach(keyword -> targets.add(new Target(library, keyword))));
		return targets;
	}

	private static StopReason stopReasonOf(HoldingSourceException.Reason reason) {
		return switch (reason) {
			case QUOTA_EXCEEDED -> StopReason.QUOTA_EXCEEDED;
			case REJECTED -> StopReason.REJECTED;
			case UNAVAILABLE -> StopReason.SOURCE_UNAVAILABLE;
			case INVALID_RESPONSE -> StopReason.INVALID_RESPONSE;
			case TEMPORARY -> throw new IllegalArgumentException("잠깐의 오류는 멈추는 이유가 아닙니다");
		};
	}

	/** 실행하는 동안 쌓는 합계 */
	private static final class Totals {

		private int calls;
		private int fetched;
		private int insertedBooks;
		private int insertedItems;
		private int alreadyPresent;
		private long fetchNanos;
		private long writeNanos;
		private final Map<HoldingSkipReason, Integer> skipped = new EnumMap<>(HoldingSkipReason.class);

		private void add(HoldingPageWriter.Outcome outcome) {
			fetched += outcome.fetched();
			insertedBooks += outcome.insertedBooks();
			insertedItems += outcome.insertedItems();
			alreadyPresent += outcome.alreadyPresent();
			outcome.skipped().forEach((reason, count) -> skipped.merge(reason, count, Integer::sum));
		}

		private HoldingImportSummary toSummary(int failedTargets, StopReason stopReason) {
			return new HoldingImportSummary(calls, fetched, insertedBooks, insertedItems, alreadyPresent, skipped,
					failedTargets, Duration.ofNanos(fetchNanos), Duration.ofNanos(writeNanos), stopReason);
		}
	}
}
