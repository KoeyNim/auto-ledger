package com.autoledger.controller;

import com.autoledger.dto.AssignCategoryRequest;
import com.autoledger.dto.CategoryDto;
import com.autoledger.dto.ManualTransactionRequest;
import com.autoledger.dto.TransactionDto;
import com.autoledger.enums.SourceType;
import com.autoledger.service.LedgerIngestService;
import com.autoledger.service.MailSyncService;
import com.autoledger.service.TransactionCommandService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/ledger")
@RequiredArgsConstructor
public class LedgerImportController {

	private final LedgerIngestService ingestService;
	private final MailSyncService mailSyncService;
	private final TransactionCommandService transactionCommandService;

	/**
	 * 1. 카테고리 목록 조회
	 */
	@GetMapping("/categories")
	public List<CategoryDto> getCategories() {
		return transactionCommandService.getCategories();
	}

	/**
	 * 2. 월별 거래 내역 조회
	 */
	@GetMapping("/transactions")
	public List<TransactionDto> getMonthlyTransactions(
			@RequestParam(required = false) Integer year,
			@RequestParam(required = false) Integer month
	) {
		LocalDate now = LocalDate.now();
		int targetYear = (year != null) ? year : now.getYear();
		int targetMonth = (month != null) ? month : now.getMonthValue();
		return transactionCommandService.getMonthlyTransactions(targetYear, targetMonth);
	}

	/**
	 * 3. 수동 단건 거래내역 등록
	 */
	@PostMapping("/transactions")
	public ResponseEntity<TransactionDto> createManualTransaction(
			@Valid @RequestBody ManualTransactionRequest request
	) {
		return ResponseEntity.ok(transactionCommandService.createManualTransaction(request));
	}

	/**
	 * 4. 미분류 내역 카테고리 지정 (+ 자동 분류 룰 등록)
	 */
	@PostMapping("/transactions/{txId}/category")
	public ResponseEntity<Map<String, Object>> assignCategory(
			@PathVariable Long txId,
			@Valid @RequestBody AssignCategoryRequest request
	) {
		int updatedCount = transactionCommandService.assignCategory(
				txId,
				request.categoryId(),
				request.registerAsRule(),
				request.ruleKeyword()
		);
		return ResponseEntity.ok(Map.of("result", "SUCCESS", "updatedCount", updatedCount));
	}

	/**
	 * 5. 화면에서 엑셀/ZIP 파일 직접 드래그 앤 드롭 업로드 (수동)
	 */
	@PostMapping("/upload")
	public ResponseEntity<Map<String, Object>> uploadFile(@RequestParam("file") MultipartFile file) throws Exception {
		int count = ingestService.processFileStream(file.getOriginalFilename(), file.getInputStream(), SourceType.EXCEL);
		return ResponseEntity.ok(Map.of("result", "SUCCESS", "processedCount", count));
	}

	/**
	 * 6. 화면에서 [메일함 동기화] 버튼 클릭 시 수동 동기화
	 */
	@PostMapping("/sync-mail")
	public ResponseEntity<Map<String, Object>> syncMailManually() {
		int count = mailSyncService.syncFromEmail();
		return ResponseEntity.ok(Map.of("result", "SUCCESS", "processedCount", count));
	}
}
