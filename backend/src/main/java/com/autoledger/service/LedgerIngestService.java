package com.autoledger.service;

import com.autoledger.entity.LedgerTransaction;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.lingala.zip4j.ZipFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class LedgerIngestService {

	private final TransactionCommandService transactionCommandService;

	@Value("${ledger.file.password:900101}")
	private String filePassword;

	/**
	 * 파일 스트림(ZIP 또는 XLSX/XLS)을 받아 파싱 후 DB에 저장 (메일/수동업로드 공통 사용)
	 */
	public int processFileStream(String fileName, InputStream inputStream, String sourceType) throws Exception {
		if (fileName == null) {
			throw new IllegalArgumentException("파일명이 비어 있습니다.");
		}
		String lowerName = fileName.toLowerCase();
		if (lowerName.endsWith(".zip")) {
			return processEncryptedZip(inputStream, sourceType);
		} else if (lowerName.endsWith(".xlsx") || lowerName.endsWith(".xls")) {
			return parseExcelAndSave(inputStream, sourceType);
		}
		throw new IllegalArgumentException("지원하지 않는 파일 형식입니다: " + fileName);
	}

	/**
	 * 1. 암호 걸린 ZIP 파일(뱅크샐러드 등) 임시 파일 기반으로 안전하게 압축 해제 후 엑셀 파싱
	 */
	private int processEncryptedZip(InputStream zipInputStream, String sourceType) throws Exception {
		Path tempZip = Files.createTempFile("auto-ledger-", ".zip");
		Path extractDir = Files.createTempDirectory("auto-ledger-unzip-");
		int savedCount = 0;

		try {
			Files.copy(zipInputStream, tempZip, StandardCopyOption.REPLACE_EXISTING);

			try (ZipFile zipFile = new ZipFile(tempZip.toFile())) {
				try {
					zipFile.setCharset(Charset.forName("UTF-8"));
				} catch (Exception ignored) {
				}
				if (zipFile.isEncrypted() && StringUtils.hasText(filePassword)) {
					zipFile.setPassword(filePassword.toCharArray());
				}
				try {
					zipFile.extractAll(extractDir.toString());
				} catch (Exception firstEx) {
					// 한글 파일명(CP949/EUC-KR) 인코딩 ZIP 대응 폴백
					log.info("UTF-8 ZIP 해제 실패, CP949 캐릭터셋으로 재시도합니다: {}", firstEx.getMessage());
					try (ZipFile cp949Zip = new ZipFile(tempZip.toFile())) {
						cp949Zip.setCharset(Charset.forName("MS949"));
						if (cp949Zip.isEncrypted() && StringUtils.hasText(filePassword)) {
							cp949Zip.setPassword(filePassword.toCharArray());
						}
						cp949Zip.extractAll(extractDir.toString());
					}
				}
			}

			try (Stream<Path> walk = Files.walk(extractDir)) {
				List<Path> excelFiles = walk
						.filter(Files::isRegularFile)
						.filter(p -> {
							String name = p.getFileName().toString().toLowerCase();
							return name.endsWith(".xlsx") || name.endsWith(".xls");
						})
						.toList();

				log.info("ZIP 압축 해제 완료: 엑셀 파일 {}개 발견", excelFiles.size());
				for (Path excelPath : excelFiles) {
					try (InputStream fis = Files.newInputStream(excelPath)) {
						savedCount += parseExcelAndSave(fis, sourceType);
					}
				}
			}
		} finally {
			deleteRecursively(extractDir);
			Files.deleteIfExists(tempZip);
		}
		return savedCount;
	}

	private void deleteRecursively(Path root) {
		if (root == null || !Files.exists(root)) {
			return;
		}
		try (Stream<Path> walk = Files.walk(root)) {
			walk.sorted(Comparator.reverseOrder())
					.map(Path::toFile)
					.forEach(File::delete);
		} catch (Exception ignored) {
		}
	}

	/**
	 * 2. 엑셀 파일(암호 걸린 엑셀 및 일반 엑셀) 파싱 및 DB 저장
	 * 뱅크샐러드('가계부 내역' 시트) 및 일반 은행/카드사 엑셀 헤더 자동 감지 지원
	 */
	private int parseExcelAndSave(InputStream excelStream, String sourceType) throws Exception {
		byte[] bytes = excelStream.readAllBytes();
		Workbook workbook;
		try {
			workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes), filePassword);
		} catch (Exception ex) {
			workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes));
		}

		try (Workbook wb = workbook) {
			List<Sheet> targetSheets = new ArrayList<>();
			Sheet bankSaladSheet = wb.getSheet("가계부 내역");
			if (bankSaladSheet != null) {
				targetSheets.add(bankSaladSheet);
			} else {
				for (int s = 0; s < wb.getNumberOfSheets(); s++) {
					targetSheets.add(wb.getSheetAt(s));
				}
			}

			List<LedgerTransaction> transactions = new ArrayList<>();
			DataFormatter formatter = new DataFormatter();

			for (Sheet sheet : targetSheets) {
				log.info("엑셀 시트 분석 시작: '{}' (총 {}행)", sheet.getSheetName(), sheet.getLastRowNum() + 1);
				ColumnMapping mapping = detectColumnMapping(sheet, formatter);
				log.info("감지된 컬럼 매핑 ({}): headerRow={}, dateCol={}, timeCol={}, typeCol={}, storeCol={}, amountCol={}, payCol={}",
						sheet.getSheetName(), mapping.headerRow, mapping.dateCol, mapping.timeCol,
						mapping.typeCol, mapping.storeCol, mapping.amountCol, mapping.paymentCol);

				for (int i = mapping.headerRow + 1; i <= sheet.getLastRowNum(); i++) {
					Row row = sheet.getRow(i);
					if (row == null) {
						continue;
					}

					Cell dateCell = row.getCell(mapping.dateCol);
					Cell timeCell = mapping.timeCol >= 0 ? row.getCell(mapping.timeCol) : null;
					LocalDateTime txDate = extractDateTime(dateCell, timeCell, formatter);
					if (txDate == null) {
						continue;
					}

					String storeName = mapping.storeCol >= 0 ? getCellValue(row.getCell(mapping.storeCol), formatter) : "";
					if (!StringUtils.hasText(storeName)) {
						continue;
					}

					long rawAmount = mapping.amountCol >= 0 ? extractAmount(row.getCell(mapping.amountCol), formatter) : 0L;
					long outAmount = mapping.withdrawCol >= 0 ? extractAmount(row.getCell(mapping.withdrawCol), formatter) : 0L;
					long inAmount = mapping.depositCol >= 0 ? extractAmount(row.getCell(mapping.depositCol), formatter) : 0L;

					String txType = "EXPENSE";
					long finalAmount = Math.abs(rawAmount);

					if (finalAmount == 0 && (outAmount != 0 || inAmount != 0)) {
						if (Math.abs(outAmount) > 0) {
							txType = "EXPENSE";
							finalAmount = Math.abs(outAmount);
						} else {
							txType = "INCOME";
							finalAmount = Math.abs(inAmount);
						}
					} else if (rawAmount > 0) {
						txType = "INCOME";
					} else if (rawAmount < 0) {
						txType = "EXPENSE";
					}

					if (mapping.typeCol >= 0) {
						String rawTypeCol = getCellValue(row.getCell(mapping.typeCol), formatter);
						if (rawTypeCol.contains("지출") || rawTypeCol.contains("출금") || rawTypeCol.contains("결제")) {
							txType = "EXPENSE";
						} else if (rawTypeCol.contains("수입") || rawTypeCol.contains("입금")) {
							txType = "INCOME";
						} else if (rawTypeCol.contains("이체")) {
							txType = "TRANSFER";
						}
					}

					if (finalAmount == 0) {
						continue;
					}

					String paymentMethod = mapping.paymentCol >= 0
							? getCellValue(row.getCell(mapping.paymentCol), formatter)
							: "";
					if (!StringUtils.hasText(paymentMethod)) {
						paymentMethod = "카드/계좌";
					}

					String memo = mapping.memoCol >= 0
							? getCellValue(row.getCell(mapping.memoCol), formatter)
							: null;

					String dedupHash = LedgerTransaction.generateHash(txDate, finalAmount, storeName, paymentMethod);
					transactions.add(LedgerTransaction.builder()
							.txDate(txDate)
							.txType(txType)
							.amount(finalAmount)
							.storeName(storeName)
							.paymentMethod(paymentMethod)
							.memo(memo)
							.sourceType(sourceType)
							.dedupHash(dedupHash)
							.build());
				}
			}

			int saved = transactionCommandService.saveBulkTransactions(transactions);
			log.info("총 {}건의 거래내역 파싱 중 신규 {}건 DB 반영 완료 (출처: {})", transactions.size(), saved, sourceType);
			return saved;
		}
	}

	/**
	 * 엑셀 상단 20행 이내에서 헤더 행을 찾아 컬럼 인덱스를 자동 매핑합니다.
	 * (뱅크샐러드: 날짜(0) | 시간(1) | 타입(2) | 대분류(3) | 소분류(4) | 내용(5) | 금액(6) | 화폐(7) | 결제수단(8) | 메모(9))
	 */
	private ColumnMapping detectColumnMapping(Sheet sheet, DataFormatter formatter) {
		int maxScanRow = Math.min(20, sheet.getLastRowNum());
		for (int r = 0; r <= maxScanRow; r++) {
			Row row = sheet.getRow(r);
			if (row == null) {
				continue;
			}
			int dateCol = -1;
			int timeCol = -1;
			int typeCol = -1;
			int storeCol = -1;
			int amountCol = -1;
			int withdrawCol = -1;
			int depositCol = -1;
			int paymentCol = -1;
			int memoCol = -1;

			short lastCell = row.getLastCellNum();
			for (int c = 0; c < lastCell; c++) {
				String header = getCellValue(row.getCell(c), formatter).replaceAll("\\s+", "");
				if (!StringUtils.hasText(header)) {
					continue;
				}
				if (dateCol == -1 && (header.equals("날짜") || header.contains("거래일") || header.contains("승인일") || header.equals("일자") || header.equals("일시"))) {
					dateCol = c;
				} else if (timeCol == -1 && (header.equals("시간") || header.contains("거래시간") || header.contains("승인시간"))) {
					timeCol = c;
				} else if (typeCol == -1 && (header.equals("타입") || header.equals("구분") || header.contains("거래구분") || header.contains("입출금구분"))) {
					typeCol = c;
				} else if (storeCol == -1 && (header.equals("내용") || header.contains("가맹점") || header.contains("적요") || header.contains("사용처") || header.contains("거래내용") || header.contains("기재내용"))) {
					storeCol = c;
				} else if (amountCol == -1 && (header.equals("금액") || header.contains("거래금액") || header.contains("승인금액") || header.contains("결제금액") || header.contains("이용금액"))) {
					amountCol = c;
				} else if (withdrawCol == -1 && (header.contains("출금") || header.contains("지출금액") || header.contains("찾으신금액"))) {
					withdrawCol = c;
				} else if (depositCol == -1 && (header.contains("입금") || header.contains("수입금액") || header.contains("맡기신금액"))) {
					depositCol = c;
				} else if (paymentCol == -1 && (header.contains("결제수단") || header.contains("카드") || header.contains("계좌") || header.equals("자산"))) {
					paymentCol = c;
				} else if (memoCol == -1 && header.contains("메모")) {
					memoCol = c;
				}
			}

			if (dateCol != -1 && (amountCol != -1 || withdrawCol != -1 || depositCol != -1)) {
				if (storeCol == -1) {
					storeCol = dateCol + 1;
				}
				return new ColumnMapping(r, dateCol, timeCol, typeCol, storeCol, amountCol, withdrawCol, depositCol, paymentCol, memoCol);
			}
		}

		// 헤더를 찾지 못한 경우 뱅크샐러드 기본 포맷(날짜0, 시간1, 타입2, 대분류3, 소분류4, 내용5, 금액6, 화폐7, 결제수단8, 메모9) 또는 기본 5열 폴백
		Row firstDataRow = sheet.getRow(1);
		if (firstDataRow != null && firstDataRow.getLastCellNum() >= 9) {
			return new ColumnMapping(0, 0, 1, 2, 5, 6, -1, -1, 8, 9);
		}
		return new ColumnMapping(0, 0, 1, 2, 3, 4, -1, -1, 5, -1);
	}

	private record ColumnMapping(
			int headerRow,
			int dateCol,
			int timeCol,
			int typeCol,
			int storeCol,
			int amountCol,
			int withdrawCol,
			int depositCol,
			int paymentCol,
			int memoCol
	) {
	}

	private LocalDateTime extractDateTime(Cell dateCell, Cell timeCell, DataFormatter formatter) {
		if (dateCell == null) {
			return null;
		}
		try {
			if (dateCell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(dateCell)) {
				LocalDateTime dt = dateCell.getLocalDateTimeCellValue();
				if (timeCell != null) {
					if (timeCell.getCellType() == CellType.NUMERIC) {
						LocalTime lt = timeCell.getLocalDateTimeCellValue().toLocalTime();
						return LocalDateTime.of(dt.toLocalDate(), lt);
					}
					String timeStr = getCellValue(timeCell, formatter).trim();
					if (timeStr.matches("\\d{1,2}:\\d{2}.*")) {
						String[] parts = timeStr.split(":");
						return LocalDateTime.of(dt.toLocalDate(),
								LocalTime.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1].substring(0, 2))));
					}
				}
				return dt;
			}
			String dateStr = getCellValue(dateCell, formatter)
					.replace(".", "-")
					.replace("/", "-")
					.trim();
			if (!StringUtils.hasText(dateStr)) {
				return null;
			}
			if (dateStr.matches("\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}.*")) {
				return LocalDateTime.parse(dateStr.substring(0, 16), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
			}
			if (dateStr.length() >= 10 && dateStr.substring(0, 10).matches("\\d{4}-\\d{2}-\\d{2}")) {
				LocalDate ld = LocalDate.parse(dateStr.substring(0, 10));
				if (timeCell != null) {
					if (timeCell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(timeCell)) {
						return LocalDateTime.of(ld, timeCell.getLocalDateTimeCellValue().toLocalTime());
					}
					String timeStr = getCellValue(timeCell, formatter).trim();
					if (timeStr.matches("\\d{1,2}:\\d{2}.*")) {
						String[] parts = timeStr.split(":");
						return LocalDateTime.of(ld,
								LocalTime.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1].substring(0, 2))));
					}
				}
				return ld.atStartOfDay();
			}
			return null;
		} catch (Exception e) {
			return null;
		}
	}

	private long extractAmount(Cell cell, DataFormatter formatter) {
		if (cell == null) {
			return 0L;
		}
		if (cell.getCellType() == CellType.NUMERIC) {
			return Math.round(cell.getNumericCellValue());
		}
		String val = getCellValue(cell, formatter).replaceAll("[^0-9-]", "");
		if (!StringUtils.hasText(val) || "-".equals(val)) {
			return 0L;
		}
		return Long.parseLong(val);
	}

	private String getCellValue(Cell cell, DataFormatter formatter) {
		if (cell == null) {
			return "";
		}
		return formatter.formatCellValue(cell).trim();
	}
}
