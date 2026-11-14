package com.autoledger.dto;

import com.autoledger.entity.LedgerTransaction;
import java.time.format.DateTimeFormatter;

public record TransactionDto(
		Long txId,
		String txDate,
		String txType,
		Long amount,
		String storeName,
		String paymentMethod,
		CategoryDto category,
		String memo,
		String sourceType
) {
	private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm");

	public static TransactionDto from(LedgerTransaction tx) {
		return new TransactionDto(
				tx.getTxId(),
				tx.getTxDate().format(FORMATTER),
				tx.getTxType(),
				tx.getAmount(),
				tx.getStoreName(),
				tx.getPaymentMethod(),
				CategoryDto.from(tx.getCategory()),
				tx.getMemo(),
				tx.getSourceType()
		);
	}
}
