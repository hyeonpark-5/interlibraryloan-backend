package com.hyeon.interlibraryloan.seed.service;

import com.hyeon.interlibraryloan.domain.book.entity.BibRecord;
import com.hyeon.interlibraryloan.domain.book.entity.Item;
import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import com.hyeon.interlibraryloan.domain.book.repository.BibRecordRepository;
import com.hyeon.interlibraryloan.domain.book.repository.ItemRepository;
import com.hyeon.interlibraryloan.domain.book.repository.MaterialTypeRepository;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;
import com.hyeon.interlibraryloan.domain.book.vo.Isbn;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.entity.Staff;
import com.hyeon.interlibraryloan.domain.member.repository.AppUserRepository;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.repository.StaffRepository;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import com.hyeon.interlibraryloan.seed.config.SeedProperties;
import com.hyeon.interlibraryloan.seed.generator.PatronSeed;
import com.hyeon.interlibraryloan.seed.generator.SampleBookGenerator;
import com.hyeon.interlibraryloan.seed.generator.SampleBookSeed;
import com.hyeon.interlibraryloan.seed.generator.SampleItemSeed;
import com.hyeon.interlibraryloan.seed.generator.SeedPlan;
import com.hyeon.interlibraryloan.seed.generator.StaffSeed;
import com.hyeon.interlibraryloan.seed.generator.SyntheticDataGenerator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 합성 데이터를 DB에 넣는다. 다시 넣으려면 로컬 DB를 비운 뒤 실행한다.
 * <ul>
 *   <li>직원과 이용자: 계정이 하나라도 있으면 넣지 않는다.</li>
 *   <li>시험용 책: 서지가 하나라도 있으면 넣지 않는다. 계정과 따로 검사하므로 계정이 이미 있어도 책만 넣을 수 있다.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class SyntheticDataSeeder {

	private final LibraryRepository libraryRepository;
	private final AppUserRepository appUserRepository;
	private final StaffRepository staffRepository;
	private final PatronRepository patronRepository;
	private final BibRecordRepository bibRecordRepository;
	private final ItemRepository itemRepository;
	private final MaterialTypeRepository materialTypeRepository;
	private final SeedProperties properties;

	@Transactional
	public SeedResult seed() {
		if (appUserRepository.count() > 0) {
			return SeedResult.skippedResult();
		}

		Map<String, Library> libraries = libraryRepository.findAll().stream()
				.collect(Collectors.toMap(Library::getCode, Function.identity()));
		SeedPlan plan = SyntheticDataGenerator.generate(new ArrayList<>(libraries.keySet()), properties);

		for (StaffSeed seed : plan.staff()) {
			AppUser user = appUserRepository.save(AppUser.create(seed.loginId(), seed.role()));
			Library library = seed.libraryCode() == null ? null : libraries.get(seed.libraryCode());
			staffRepository.save(Staff.create(user, seed.name(), library));
		}
		for (PatronSeed seed : plan.patrons()) {
			AppUser user = appUserRepository.save(AppUser.create(seed.loginId(), UserRole.PATRON));
			patronRepository.save(Patron.builder()
					.library(libraries.get(seed.libraryCode()))
					.cardNumber(seed.cardNumber())
					.name(seed.name())
					.email(seed.email())
					.phone(seed.phone())
					.birthDate(seed.birthDate())
					.status(seed.status())
					.suspendedUntil(seed.suspendedUntil())
					.appUser(user)
					.build());
		}
		return SeedResult.created(plan.staff().size(), plan.patrons().size());
	}

	/**
	 * 시험용 책을 넣는다. 서비스 키가 없어도 API를 바로 눌러볼 수 있게 하는 데이터다. 실제 소장 자료는 load 프로필로 받는다.
	 */
	@Transactional
	public SampleBookSeedResult seedSampleBooks() {
		if (bibRecordRepository.count() > 0) {
			return SampleBookSeedResult.skippedResult();
		}

		Map<String, Library> libraries = libraryRepository.findAll().stream()
				.collect(Collectors.toMap(Library::getCode, Function.identity()));
		Map<String, MaterialType> materialTypes = materialTypeRepository.findAll().stream()
				.collect(Collectors.toMap(MaterialType::getCode, Function.identity()));
		List<SampleBookSeed> books = SampleBookGenerator.generate(
				new ArrayList<>(libraries.keySet()), properties.referenceDate());

		int itemCount = 0;
		for (SampleBookSeed book : books) {
			BibRecord bibRecord = bibRecordRepository.save(BibRecord.builder()
					.isbn(Isbn.parse(book.isbn13()))
					.title(book.title())
					.author(book.author())
					.publisher(book.publisher())
					.publishedYear(book.publishedYear())
					.kdc(book.kdc())
					.build());
			for (SampleItemSeed item : book.items()) {
				itemRepository.save(Item.builder()
						.library(libraries.get(item.libraryCode()))
						.bibRecord(bibRecord)
						.barcode(item.barcode())
						.callNumber(item.callNumber())
						.shelfLocation(item.shelfLocation())
						.materialType(materialTypes.get(item.materialTypeCode()))
						.status(ItemStatus.AVAILABLE)
						.interlibraryLendable(true)
						.acquiredAt(item.acquiredAt())
						.accessoryNote(item.accessoryNote())
						.build());
				itemCount++;
			}
		}
		return SampleBookSeedResult.created(books.size(), itemCount);
	}
}
