package com.autoledger.dto;

import com.autoledger.enums.TxType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ManualTransactionRequest(
		@NotBlank String txDate,
		@NotNull TxType txType,
		@NotBlank String storeName,
		@NotNull @Positive Long amount,
		String paymentMethod,
		Long categoryId,
		String memo
) {
}
