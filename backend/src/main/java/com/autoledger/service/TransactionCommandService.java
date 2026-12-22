package com.autoledger.service;

import com.autoledger.dto.CategoryDto;
import com.autoledger.dto.ManualTransactionRequest;
import com.autoledger.dto.TransactionDto;
import com.autoledger.entity.Category;
import com.autoledger.entity.CategoryRule;
import com.autoledger.entity.LedgerTransaction;
import com.autoledger.enums.SourceType;
import com.autoledger.repository.CategoryRepository;
import com.autoledger.repository.CategoryRuleRepository;
import com.autoledger.repository.LedgerTransactionRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Transactional
public class TransactionCommandService {

	private final LedgerTransactionRepository txRepository;
	private final CategoryRuleRepository ruleRepository;
	private final CategoryRepository categoryRepository;

	@Transactional(readOnly = true)
	public List<CategoryDto> getCategories() {
		return categoryRepository.findAllByOrderBySortOrderAscCategoryIdAsc().stream()
				.map(CategoryDto::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<TransactionDto> getMonthlyTransactions(int year, int month) {
		YearMonth ym = YearMonth.of(year, month);
		LocalDateTime start = ym.atDay(1).atStartOfDay();
		LocalDateTime end = ym.plusMonths(1).atDay(1).atStartOfDay();
		return txRepository.findMonthlyTransactions(start, end).stream()
				.map(TransactionDto::from)
				.toList();
	}

	/**
	 * 엑셀/이메일 파싱 리스트 일괄 저장 (중복 제거 + 자동 카테고리 매칭)
	 */
	public int saveBulkTransactions(List<LedgerTransaction> parsedList) {
		if (parsedList == null || parsedList.isEmpty()) {
			return 0;
		}

		// 요청 내부 중복 해시 제거
		Map<String, LedgerTransaction> uniqueIncoming = new LinkedHashMap<>();
		for (LedgerTransaction tx : parsedList) {
			if (tx.getDedupHash() == null) {
				tx.setDedupHash(LedgerTransaction.generateHash(
						tx.getTxDate(), tx.getAmount(), tx.getStoreName(), tx.getPaymentMethod()));
			}
			uniqueIncoming.putIfAbsent(tx.getDedupHash(), tx);
		}

		// 1. 이미 저장된 거래내역 해시 조회 후 필터링 (Idempotency 보장)
		Set<String> existingHashes = txRepository.findExistingHashes(uniqueIncoming.keySet());

		List<LedgerTransaction> newTransactions = uniqueIncoming.values().stream()
				.filter(tx -> !existingHashes.contains(tx.getDedupHash()))
				.toList();

		if (newTransactions.isEmpty()) {
			return 0;
		}

		// 2. 등록된 자동 분류 룰(키워드) 전체 로드 후 매칭
		List<CategoryRule> rules = ruleRepository.findAllByOrderByPriorityAsc();
		for (LedgerTransaction tx : newTransactions) {
			if (tx.getCategory() == null) {
				rules.stream()
						.filter(rule -> tx.getStoreName().contains(rule.getKeyword()))
						.findFirst()
						.ifPresent(matchedRule -> tx.setCategory(matchedRule.getCategory()));
			}
		}

		// 3. 신규 건만 일괄 Insert
		txRepository.saveAll(newTransactions);
		return newTransactions.size();
	}

	/**
	 * 수동 단건 내역 등록
	 */
	public TransactionDto createManualTransaction(ManualTransactionRequest request) {
		LocalDate date = LocalDate.parse(request.txDate());
		LocalDateTime dateTime = LocalDateTime.of(date, LocalTime.now().withSecond(0).withNano(0));

		Category category = null;
		if (request.categoryId() != null) {
			category = categoryRepository.findById(request.categoryId()).orElse(null);
		} else {
			List<CategoryRule> rules = ruleRepository.findAllByOrderByPriorityAsc();
			category = rules.stream()
					.filter(rule -> request.storeName().contains(rule.getKeyword()))
					.findFirst()
					.map(CategoryRule::getCategory)
					.orElse(null);
		}

		String paymentMethod = StringUtils.hasText(request.paymentMethod()) ? request.paymentMethod() : "현금";
		String dedupHash = LedgerTransaction.generateHash(dateTime, request.amount(), request.storeName(), paymentMethod);

		LedgerTransaction tx = LedgerTransaction.builder()
				.txDate(dateTime)
				.txType(request.txType())
				.amount(request.amount())
				.storeName(request.storeName().trim())
				.paymentMethod(paymentMethod)
				.category(category)
				.memo(request.memo())
				.sourceType(SourceType.MANUAL)
				.dedupHash(dedupHash)
				.build();

		return TransactionDto.from(txRepository.save(tx));
	}

	/**
	 * UI에서 미분류 내역의 카테고리를 지정할 때 호출 (자동 룰 등록 옵션 포함)
	 */
	public int assignCategory(Long txId, Long categoryId, boolean registerAsRule, String ruleKeyword) {
		LedgerTransaction tx = txRepository.findById(txId)
				.orElseThrow(() -> new IllegalArgumentException("거래 내역을 찾을 수 없습니다: " + txId));
		Category category = categoryRepository.findById(categoryId)
				.orElseThrow(() -> new IllegalArgumentException("카테고리를 찾을 수 없습니다: " + categoryId));

		tx.setCategory(category);
		int updatedCount = 1;

		// "앞으로 이 키워드는 항상 이 카테고리로 분류" 체크 시 룰 추가 + 기존 미분류 건 일괄 반영
		if (registerAsRule && StringUtils.hasText(ruleKeyword)) {
			String trimmedKeyword = ruleKeyword.trim();
			if (!ruleRepository.existsByKeyword(trimmedKeyword)) {
				ruleRepository.save(CategoryRule.builder()
						.keyword(trimmedKeyword)
						.category(category)
						.priority(10)
						.build());
			}
			updatedCount += txRepository.bulkUpdateCategoryByKeyword(trimmedKeyword, category);
		}
		return updatedCount;
	}
}
