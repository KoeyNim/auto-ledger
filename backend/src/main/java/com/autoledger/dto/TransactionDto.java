package com.autoledger.dto;

import com.autoledger.entity.LedgerTransaction;
import com.autoledger.enums.SourceType;
import com.autoledger.enums.TxType;
import java.time.format.DateTimeFormatter;

public record TransactionDto(
		Long txId,
		String txDate,
		TxType txType,
		Long amount,
		String storeName,
		String paymentMethod,
		CategoryDto category,
		String memo,
		SourceType sourceType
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
