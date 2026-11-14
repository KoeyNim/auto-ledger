package com.autoledger.runner;

import com.autoledger.entity.Category;
import com.autoledger.entity.CategoryRule;
import com.autoledger.entity.LedgerTransaction;
import com.autoledger.repository.CategoryRepository;
import com.autoledger.repository.CategoryRuleRepository;
import com.autoledger.service.MailSyncService;
import com.autoledger.service.TransactionCommandService;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StartupMailSyncRunner implements ApplicationRunner {

	private final CategoryRepository categoryRepository;
	private final CategoryRuleRepository categoryRuleRepository;
	private final TransactionCommandService transactionCommandService;
	private final MailSyncService mailSyncService;

	@Value("${ledger.mail.enabled:false}")
	private boolean mailSyncEnabled;

	@Override
	public void run(ApplicationArguments args) {
		initDefaultDataIfEmpty();

		if (mailSyncEnabled) {
			log.info("=== 로컬 가계부 서버 기동: 미수집 이메일 거래내역 확인 시작 ===");
			int count = mailSyncService.syncFromEmail();
			log.info("=== 기동 시 이메일 자동 수집 완료 (반영 건수: {}건) ===", count);
		}
	}

	private void initDefaultDataIfEmpty() {
		if (categoryRepository.count() > 0) {
			return;
		}
		log.info("기본 카테고리 및 자동 분류 규칙 초기 데이터를 생성합니다.");

		Category food = categoryRepository.save(Category.builder()
				.name("식비").txType("EXPENSE").colorCode("#EF4444").sortOrder(1).build());
		Category cafe = categoryRepository.save(Category.builder()
				.name("카페/간식").txType("EXPENSE").colorCode("#F59E0B").sortOrder(2).build());
		Category transport = categoryRepository.save(Category.builder()
				.name("교통/차량").txType("EXPENSE").colorCode("#3B82F6").sortOrder(3).build());
		Category shopping = categoryRepository.save(Category.builder()
				.name("쇼핑/생활").txType("EXPENSE").colorCode("#8B5CF6").sortOrder(4).build());
		Category fixed = categoryRepository.save(Category.builder()
				.name("고정지출").txType("EXPENSE").colorCode("#6B7280").sortOrder(5).build());
		Category salary = categoryRepository.save(Category.builder()
				.name("급여/수입").txType("INCOME").colorCode("#10B981").sortOrder(6).build());

		categoryRuleRepository.saveAll(List.of(
				CategoryRule.builder().keyword("스타벅스").category(cafe).priority(10).build(),
				CategoryRule.builder().keyword("메가커피").category(cafe).priority(10).build(),
				CategoryRule.builder().keyword("코레일").category(transport).priority(10).build(),
				CategoryRule.builder().keyword("택시").category(transport).priority(10).build(),
				CategoryRule.builder().keyword("쿠팡").category(shopping).priority(10).build()
		));

		LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);
		transactionCommandService.saveBulkTransactions(List.of(
				LedgerTransaction.builder()
						.txDate(now.withDayOfMonth(1).withHour(9).withMinute(0))
						.txType("INCOME")
						.amount(4500000L)
						.storeName("월급여 입금")
						.paymentMethod("토스뱅크")
						.category(salary)
						.sourceType("EXCEL")
						.build(),
				LedgerTransaction.builder()
						.txDate(now.minusHours(2))
						.txType("EXPENSE")
						.amount(9500L)
						.storeName("김밥천국 강남점")
						.paymentMethod("신한카드")
						.category(null)
						.sourceType("EMAIL")
						.build(),
				LedgerTransaction.builder()
						.txDate(now.minusHours(5))
						.txType("EXPENSE")
						.amount(4500L)
						.storeName("스타벅스 코리아")
						.paymentMethod("토스뱅크")
						.category(cafe)
						.sourceType("EMAIL")
						.build(),
				LedgerTransaction.builder()
						.txDate(now.minusDays(1))
						.txType("EXPENSE")
						.amount(14200L)
						.storeName("코레일유통")
						.paymentMethod("국민카드")
						.category(transport)
						.sourceType("EXCEL")
						.build(),
				LedgerTransaction.builder()
						.txDate(now.minusDays(2))
						.txType("EXPENSE")
						.amount(65000L)
						.storeName("관리비 자동이체")
						.paymentMethod("토스뱅크")
						.category(fixed)
						.sourceType("EXCEL")
						.build()
		));
	}
}
