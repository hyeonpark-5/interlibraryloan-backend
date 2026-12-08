package com.hyeon.interlibraryloan.domain.loanrequest.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyeon.interlibraryloan.EventListenerAwait;
import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.fixture.BookFixtures;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.loanrequest.service.AdjustableClock;
import com.hyeon.interlibraryloan.domain.loanrequest.service.FixedClockTestConfiguration;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Staff;
import com.hyeon.interlibraryloan.domain.member.fixture.MemberFixtures;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * HTTP 요청에서 DB까지 한 줄로 이어지는 흐름. 앱 전체를 띄우고 요청을 순서대로 보낸다.
 * <p>
 * 서비스 테스트는 HTTP를 거치지 않고, 컨트롤러 테스트는 DB를 거치지 않는다.
 * 여기서는 둘을 이어서, 계정 헤더가 행위자가 되고 그 행위자로 상태가 실제로 바뀌는지를 본다.
 * 요청마다 실제처럼 따로 커밋되도록 테스트에 트랜잭션을 걸지 않고, 끝나면 만든 데이터를 지운다.
 * <p>
 * 강남도서관(MA) 이용자가 정독도서관(MT) 책을 신청한다. 강남이 요청관, 정독이 제공관이다.
 * 오늘은 2098-06-01이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class LoanRequestApiFlowTest {

	static final String ISBN = "9791190000208";
	static final String BARCODE = "EMT-APIFLOW-1";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	KafkaListenerEndpointRegistry listenerRegistry;

	@Autowired
	KafkaAdmin kafkaAdmin;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	AdjustableClock clock;

	@Autowired
	LibraryRepository libraryRepository;

	@Autowired
	AppUserRepository appUserRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	StaffRepository staffRepository;

	@Autowired
	BibRecordRepository bibRecordRepository;

	@Autowired
	ItemRepository itemRepository;

	@Autowired
	MaterialTypeRepository materialTypeRepository;

	/** 계정 id. 요청 헤더에 넣는 값이다 */
	long requester;
	long otherPatron;
	long borrowingLibrarian;
	long lendingLibrarian;

	/** 이용자 id. 대출 처리에서 책을 받는 사람으로 넣는 값이다 */
	long requesterPatronId;
	long otherPatronId;

	long itemId;

	@BeforeEach
	void setUp() {
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Library jeongdok = libraryRepository.findByCode("MT").orElseThrow();
		MaterialType general = materialTypeRepository.findById("GENERAL").orElseThrow();

		AppUser requesterAccount = account("apiflow-patron-1", UserRole.PATRON);
		requester = requesterAccount.getId();
		requesterPatronId = patronRepository
				.save(MemberFixtures.patronWithAccount(gangnam, "MA-APIFLOW-1", requesterAccount)).getId();
		AppUser otherAccount = account("apiflow-patron-2", UserRole.PATRON);
		otherPatron = otherAccount.getId();
		otherPatronId = patronRepository
				.save(MemberFixtures.patronWithAccount(gangnam, "MA-APIFLOW-2", otherAccount)).getId();
		borrowingLibrarian = librarian("apiflow-borrowing", gangnam);
		lendingLibrarian = librarian("apiflow-lending", jeongdok);

		BibRecord bib = bibRecordRepository.save(BookFixtures.bibRecord(ISBN));
		itemId = itemRepository.save(BookFixtures.availableItem(jeongdok, bib, general, BARCODE)).getId();
	}

	@AfterEach
	void cleanUp() {
		clock.reset();
		EventListenerAwait.untilCaughtUp(jdbcTemplate, listenerRegistry, kafkaAdmin, Duration.ofSeconds(30));
		String requests = "select r.id from loan_request r join item i on i.id = r.item_id where i.barcode = '"
				+ BARCODE + "'";
		for (String table : List.of("loan", "shipment", "loan_request_cancellation", "loan_request_history",
				"notification")) {
			jdbcTemplate.update("delete from " + table + " where loan_request_id in (" + requests + ")");
		}
		jdbcTemplate.update("delete from loan_request where id in (" + requests + ")");
		jdbcTemplate.update("delete from staff where user_id in (select id from app_user where login_id like 'apiflow-%')");
		jdbcTemplate.update("delete from patron where card_number like 'MA-APIFLOW-%'");
		jdbcTemplate.update("delete from app_user where login_id like 'apiflow-%'");
		jdbcTemplate.update("delete from item where barcode = ?", BARCODE);
		jdbcTemplate.update("delete from bib_record where isbn13 = ?", ISBN);
		jdbcTemplate.update("delete from loan_request_no_counter where request_date = ?",
				FixedClockTestConfiguration.TODAY);
	}

	private AppUser account(String loginId, UserRole role) {
		return appUserRepository.save(AppUser.create(loginId, role));
	}

	private long librarian(String loginId, Library library) {
		AppUser account = account(loginId, UserRole.LIBRARIAN);
		staffRepository.save(Staff.create(account, "흐름테스트사서", library));
		return account.getId();
	}

	/** 그 계정으로 POST를 보낸다. 본문이 있으면 JSON으로 싣는다 */
	private ResultActions send(Long userId, String path, String json) throws Exception {
		MockHttpServletRequestBuilder request = post(path);
		if (userId != null) {
			request.header("X-User-Id", userId);
		}
		if (json != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return mockMvc.perform(request);
	}

	/** 이용자가 신청하고 요청 id를 돌려준다 */
	private long request() throws Exception {
		String body = send(requester, "/api/patron/loan-requests", "{\"itemId\": " + itemId + "}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.requestNo").value(matchesPattern("LR-20980601-\\d{6}")))
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.loanRequestId")).longValue();
	}

	/** 이용자가 자기 신청 상세를 조회한다 */
	private ResultActions patronDetail(long requestId) throws Exception {
		return mockMvc.perform(get("/api/patron/loan-requests/" + requestId).header("X-User-Id", requester));
	}

	/** 사서가 요청 상세를 조회한다 */
	private ResultActions staffDetail(long requestId, long librarian) throws Exception {
		return mockMvc.perform(get("/api/staff/loan-requests/" + requestId).header("X-User-Id", librarian));
	}

	/** 사서 행동 주소 */
	private static String staff(long requestId, String action) {
		return "/api/staff/loan-requests/" + requestId + "/" + action;
	}

	private String requestStatus(long requestId) {
		return jdbcTemplate.queryForObject("select status from loan_request where id = ?", String.class, requestId);
	}

	private String itemStatus() {
		return jdbcTemplate.queryForObject("select status from item where id = ?", String.class, itemId);
	}

	private List<String> historyActions(long requestId) {
		return jdbcTemplate.queryForList(
				"select action from loan_request_history where loan_request_id = ? order by id", String.class, requestId);
	}

	private void assertState(long requestId, String requestStatus, String itemStatus) {
		assertThat(requestStatus(requestId)).as("요청 상태").isEqualTo(requestStatus);
		assertThat(itemStatus()).as("자료 상태").isEqualTo(itemStatus);
	}

	@Test
	@DisplayName("내 정보는 헤더의 계정이 이용자인지 사서인지와 이름, 도서관을 알려준다")
	void me() throws Exception {
		mockMvc.perform(get("/api/me").header("X-User-Id", requester))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.userId").value((int) requester))
				.andExpect(jsonPath("$.loginId").value("apiflow-patron-1"))
				.andExpect(jsonPath("$.type").value("PATRON"))
				.andExpect(jsonPath("$.role").value("PATRON"))
				.andExpect(jsonPath("$.name").value("테스트이용자"))
				.andExpect(jsonPath("$.library.code").value("MA"))
				.andExpect(jsonPath("$.patronId").value((int) requesterPatronId));
		mockMvc.perform(get("/api/me").header("X-User-Id", lendingLibrarian))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.type").value("LIBRARIAN"))
				.andExpect(jsonPath("$.role").value("LIBRARIAN"))
				.andExpect(jsonPath("$.name").value("흐름테스트사서"))
				.andExpect(jsonPath("$.library.code").value("MT"))
				.andExpect(jsonPath("$.patronId").isEmpty());
		mockMvc.perform(get("/api/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	@DisplayName("신청, 발송, 도착, 대출, 반납, 회송, 완료가 HTTP 요청으로 이어지고 책은 서가로 돌아온다")
	void fullFlow() throws Exception {
		// 1. 이용자가 신청한다
		long id = request();
		assertState(id, "REQUESTED", "RESERVED");
		patronDetail(id)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.stage.code").value("PREPARING_SHIPMENT"))
				.andExpect(jsonPath("$.cancellable").value(true));
		// 제공관 사서에게는 발송 버튼이 보이고 이용자 이름이 가려진다. 요청관 사서는 이름을 그대로 본다
		staffDetail(id, lendingLibrarian)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.relation").value("LENDING_LIBRARIAN"))
				.andExpect(jsonPath("$.availableActions").value(hasItem("SHIP")))
				.andExpect(jsonPath("$.patron.name").value("테****자"))
				.andExpect(jsonPath("$.patron.patronId").isEmpty());
		staffDetail(id, borrowingLibrarian)
				.andExpect(jsonPath("$.relation").value("BORROWING_LIBRARIAN"))
				.andExpect(jsonPath("$.patron.name").value("테스트이용자"))
				.andExpect(jsonPath("$.patron.cardNumber").value("MA-APIFLOW-1"));

		// 제공관 사서의 보낼 것 목록에 나오고, 요청관 사서는 요청 번호로도 찾을 수 있다
		mockMvc.perform(get("/api/staff/loan-requests?side=LENDING&status=REQUESTED")
						.header("X-User-Id", lendingLibrarian))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].loanRequestId").value(hasItem((int) id)));
		mockMvc.perform(get("/api/staff/loan-requests?requestNo=LR-20980601-000001")
						.header("X-User-Id", borrowingLibrarian))
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].patronName").value("테스트이용자"));

		// 2. 제공관 사서가 발송한다
		send(lendingLibrarian, staff(id, "ship"), "{\"trackingNo\": \"T-1\", \"conditionNote\": \"양호\"}")
				.andExpect(status().isNoContent());
		assertState(id, "SHIPPED", "LENT_OUT");

		// 요청관 데스크에 온 책을 스캔하면 그 책에 걸린 요청이 나온다
		mockMvc.perform(get("/api/staff/items").param("barcode", BARCODE).header("X-User-Id", borrowingLibrarian))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].status").value("LENT_OUT"))
				.andExpect(jsonPath("$.items[0].activeRequest.loanRequestId").value((int) id))
				.andExpect(jsonPath("$.items[0].activeRequest.status").value("SHIPPED"));

		// 3. 요청관 사서가 도착을 확인한다. 강남도서관은 6월 4일에 쉬므로 업무일 7일 뒤는 9일이다
		send(borrowingLibrarian, staff(id, "arrive"), null).andExpect(status().isNoContent());
		assertState(id, "ARRIVED", "LENT_OUT");
		assertThat(jdbcTemplate.queryForObject("select pickup_due_date from loan_request where id = ?",
				LocalDate.class, id)).isEqualTo(LocalDate.of(2098, 6, 9));

		// 4. 요청관 사서가 신청자 본인에게 대출한다. 받는 사람은 상세에 나온 이용자 id로 넣는다. 반납예정일은 15일 뒤다
		String arrivedDetail = staffDetail(id, borrowingLibrarian)
				.andExpect(jsonPath("$.availableActions").value(hasItem("CHECK_OUT")))
				.andReturn().getResponse().getContentAsString();
		long receiverPatronId = ((Number) JsonPath.read(arrivedDetail, "$.patron.patronId")).longValue();
		assertThat(receiverPatronId).isEqualTo(requesterPatronId);
		send(borrowingLibrarian, staff(id, "check-out"), "{\"receiverPatronId\": " + receiverPatronId + "}")
				.andExpect(status().isNoContent());
		assertState(id, "ON_LOAN", "LENT_OUT");
		assertThat(jdbcTemplate.queryForObject("select due_date from loan where loan_request_id = ?",
				LocalDate.class, id)).isEqualTo(LocalDate.of(2098, 6, 16));
		patronDetail(id)
				.andExpect(jsonPath("$.stage.code").value("ON_LOAN"))
				.andExpect(jsonPath("$.dueDate").value("2098-06-16"))
				.andExpect(jsonPath("$.cancellable").value(false));

		// 5. 요청관에서 반납받는다
		send(borrowingLibrarian, staff(id, "check-in"), null).andExpect(status().isNoContent());
		assertState(id, "RETURNED", "LENT_OUT");

		// 6. 요청관 사서가 제공관으로 돌려보낸다
		send(borrowingLibrarian, staff(id, "return-ship"), "{}").andExpect(status().isNoContent());
		assertState(id, "RETURN_SHIPPED", "LENT_OUT");

		// 7. 제공관 사서가 받아서 검수한다
		send(lendingLibrarian, staff(id, "complete"), "{\"inspection\": \"NORMAL\"}")
				.andExpect(status().isNoContent());
		assertState(id, "COMPLETED", "AVAILABLE");

		// 이용자에게는 반납 완료로 보이고, 내 신청 목록의 지난 것에 나온다
		patronDetail(id).andExpect(jsonPath("$.stage.label").value("반납 완료"));
		mockMvc.perform(get("/api/patron/loan-requests?scope=PAST").header("X-User-Id", requester))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].loanRequestId").value(id));
		mockMvc.perform(get("/api/patron/loan-requests/" + id).header("X-User-Id", otherPatron))
				.andExpect(status().isNotFound());

		// 사서 상세에는 끝난 요청의 이력 일곱 줄과 배송 두 건이 나오고, 더 할 수 있는 행동은 없다
		staffDetail(id, lendingLibrarian)
				.andExpect(jsonPath("$.status").value("COMPLETED"))
				.andExpect(jsonPath("$.availableActions").isEmpty())
				.andExpect(jsonPath("$.history.length()").value(7))
				.andExpect(jsonPath("$.shipments.length()").value(2));
		staffDetail(id, requester).andExpect(status().isNotFound());

		// 이력이 행동마다 한 줄씩, 배송이 발송과 회송 한 건씩 남고 둘 다 도착 처리됐다
		assertThat(historyActions(id)).containsExactly(
				"REQUEST", "SHIP", "ARRIVE", "CHECK_OUT", "CHECK_IN", "RETURN_SHIP", "COMPLETE");
		assertThat(jdbcTemplate.queryForList(
				"select direction from shipment where loan_request_id = ? and received_at is not null order by id",
				String.class, id)).containsExactly("OUTBOUND", "RETURN");
	}

	@Test
	@DisplayName("발송 불가 확인, 재개, 다시 확인 뒤 이용자가 취소하면 책은 기록된 사유대로 소재 불명이 된다")
	void unfulfillableFlow() throws Exception {
		long id = request();

		// 메모가 필요한 사유를 메모 없이 보내면 받지 않고, 상태도 그대로다
		send(lendingLibrarian, staff(id, "mark-unfulfillable"), "{\"reason\": \"OTHER\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		assertState(id, "REQUESTED", "RESERVED");

		// 서가에 없음으로 확인한다. 책은 아직 배정된 채다
		send(lendingLibrarian, staff(id, "mark-unfulfillable"), "{\"reason\": \"NOT_ON_SHELF\"}")
				.andExpect(status().isNoContent());
		assertState(id, "UNFULFILLABLE", "RESERVED");

		// 책을 다시 찾아 발송 대기로 되돌린다. 기록했던 사유는 지워진다
		send(lendingLibrarian, staff(id, "resume"), null).andExpect(status().isNoContent());
		assertState(id, "REQUESTED", "RESERVED");
		assertThat(jdbcTemplate.queryForObject(
				"select count(*) from loan_request_cancellation where loan_request_id = ?", Integer.class, id)).isZero();

		// 다시 확인하고, 이용자가 취소한다
		send(lendingLibrarian, staff(id, "mark-unfulfillable"), "{\"reason\": \"NOT_ON_SHELF\"}")
				.andExpect(status().isNoContent());
		send(requester, "/api/patron/loan-requests/" + id + "/cancel", null).andExpect(status().isNoContent());

		// 이용자가 취소했지만 사서가 기록한 사유로 처리된다
		assertState(id, "CANCELLED", "MISSING");
		assertThat(jdbcTemplate.queryForObject(
				"select cancel_reason_code from loan_request_cancellation where loan_request_id = ?",
				String.class, id)).isEqualTo("NOT_ON_SHELF");
		assertThat(historyActions(id)).containsExactly(
				"REQUEST", "MARK_UNFULFILLABLE", "RESUME", "MARK_UNFULFILLABLE", "CANCEL");
	}

	@Test
	@DisplayName("수령 기한이 지나면 미수령으로 처리하고, 요청관이 돌려보내 제공관이 받으면 끝난다")
	void unclaimedFlow() throws Exception {
		long id = request();
		send(lendingLibrarian, staff(id, "ship"), null).andExpect(status().isNoContent());
		send(borrowingLibrarian, staff(id, "arrive"), null).andExpect(status().isNoContent());

		// 수령 기한(6월 9일) 당일까지는 미수령으로 처리할 수 없다
		clock.moveTo(LocalDate.of(2098, 6, 9));
		send(borrowingLibrarian, staff(id, "expire-pickup"), null)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PICKUP_DEADLINE_NOT_PASSED"));
		assertState(id, "ARRIVED", "LENT_OUT");

		// 다음 날에는 처리할 수 있다
		clock.moveTo(LocalDate.of(2098, 6, 10));
		send(borrowingLibrarian, staff(id, "expire-pickup"), null).andExpect(status().isNoContent());
		assertState(id, "UNCLAIMED", "LENT_OUT");

		send(borrowingLibrarian, staff(id, "return-ship"), null).andExpect(status().isNoContent());
		send(lendingLibrarian, staff(id, "complete"), "{\"inspection\": \"DAMAGED\"}")
				.andExpect(status().isNoContent());
		assertState(id, "COMPLETED", "DAMAGED");
		assertThat(historyActions(id)).containsExactly(
				"REQUEST", "SHIP", "ARRIVE", "EXPIRE_PICKUP", "RETURN_SHIP", "COMPLETE");
	}

	@Test
	@DisplayName("틀린 사람이나 틀린 순서로 요청하면 거절하고, 상태와 이력은 그대로다")
	void rejectionsKeepState() throws Exception {
		long id = request();

		// 발송 전
		send(null, staff(id, "ship"), null)
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		send(borrowingLibrarian, staff(id, "ship"), null)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("LOAN_REQUEST_NOT_PERMITTED"));
		send(lendingLibrarian, staff(id, "complete"), "{\"inspection\": \"NORMAL\"}")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("LOAN_REQUEST_INVALID_STATE"));
		send(otherPatron, "/api/patron/loan-requests/" + id + "/cancel", null)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("LOAN_REQUEST_NOT_PERMITTED"));
		send(otherPatron, "/api/patron/loan-requests", "{\"itemId\": " + itemId + "}")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("LOAN_REQUEST_BLOCKED"))
				.andExpect(jsonPath("$.reasons[*].code").value(hasItem("ITEM_NOT_AVAILABLE")));
		send(lendingLibrarian, staff(id + 100_000, "ship"), null)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("LOAN_REQUEST_NOT_FOUND"));
		assertState(id, "REQUESTED", "RESERVED");

		// 발송 뒤에는 이용자가 취소할 수 없다
		send(lendingLibrarian, staff(id, "ship"), null).andExpect(status().isNoContent());
		send(requester, "/api/patron/loan-requests/" + id + "/cancel", null)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("LOAN_REQUEST_INVALID_STATE"));
		assertState(id, "SHIPPED", "LENT_OUT");

		// 도착 뒤에는 신청자 본인이 아닌 사람에게 내줄 수 없다
		send(borrowingLibrarian, staff(id, "arrive"), null).andExpect(status().isNoContent());
		send(borrowingLibrarian, staff(id, "check-out"), "{\"receiverPatronId\": " + otherPatronId + "}")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("INVALID_RECEIVER"));
		assertState(id, "ARRIVED", "LENT_OUT");

		// 거절된 요청은 이력을 남기지 않는다
		assertThat(historyActions(id)).containsExactly("REQUEST", "SHIP", "ARRIVE");
	}
}
