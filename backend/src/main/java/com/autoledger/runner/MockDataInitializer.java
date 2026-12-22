package com.autoledger.runner;

import com.autoledger.entity.Category;
import com.autoledger.entity.LedgerTransaction;
import com.autoledger.enums.DefaultCategory;
import com.autoledger.enums.SourceType;
import com.autoledger.enums.TxType;
import com.autoledger.repository.CategoryRepository;
import com.autoledger.repository.LedgerTransactionRepository;
import com.autoledger.service.TransactionCommandService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 개발/테스트용 Mock 거래 내역 데이터를 생성합니다.
 * application.yml (또는 dev 프로필)에서 ledger.mock.enabled=true 로 설정된 경우에만 실행됩니다.
 */
@Slf4j
@Order(2)
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ledger.mock", name = "enabled", havingValue = "true")
public class MockDataInitializer implements ApplicationRunner {

	private final CategoryRepository categoryRepository;
	private final LedgerTransactionRepository txRepository;
	private final TransactionCommandService transactionCommandService;

	@Override
	public void run(ApplicationArguments args) {
		if (txRepository.count() > 0) {
			log.info("기존 거래 내역이 존재하여 Mock 데이터 생성을 건너뜁니다.");
			return;
		}

		Map<String, Category> categoryByName = categoryRepository.findAll().stream()
				.collect(Collectors.toMap(Category::getName, Function.identity(), (a, b) -> a));

		LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);
		int inserted = transactionCommandService.saveBulkTransactions(List.of(
				LedgerTransaction.builder()
						.txDate(now.withDayOfMonth(1).withHour(9).withMinute(0))
						.txType(TxType.INCOME)
						.amount(4500000L)
						.storeName("월급여 입금")
						.paymentMethod("토스뱅크")
						.category(categoryByName.get(DefaultCategory.SALARY.getDisplayName()))
						.sourceType(SourceType.EXCEL)
						.build(),
				LedgerTransaction.builder()
						.txDate(now.minusHours(2))
						.txType(TxType.EXPENSE)
						.amount(9500L)
						.storeName("김밥천국 강남점")
						.paymentMethod("신한카드")
						.category(null)
						.sourceType(SourceType.EMAIL)
						.build(),
				LedgerTransaction.builder()
						.txDate(now.minusHours(5))
						.txType(TxType.EXPENSE)
						.amount(4500L)
						.storeName("스타벅스 코리아")
						.paymentMethod("토스뱅크")
						.category(categoryByName.get(DefaultCategory.CAFE.getDisplayName()))
						.sourceType(SourceType.EMAIL)
						.build(),
				LedgerTransaction.builder()
						.txDate(now.minusDays(1))
						.txType(TxType.EXPENSE)
						.amount(14200L)
						.storeName("코레일유통")
						.paymentMethod("국민카드")
						.category(categoryByName.get(DefaultCategory.TRANSPORT.getDisplayName()))
						.sourceType(SourceType.EXCEL)
						.build(),
				LedgerTransaction.builder()
						.txDate(now.minusDays(2))
						.txType(TxType.EXPENSE)
						.amount(65000L)
						.storeName("관리비 자동이체")
						.paymentMethod("토스뱅크")
						.category(categoryByName.get(DefaultCategory.FIXED.getDisplayName()))
						.sourceType(SourceType.EXCEL)
						.build()
		));
		log.info("=== Mock 거래 내역 데이터 생성 완료 (반영 건수: {}건) ===", inserted);
	}
}
