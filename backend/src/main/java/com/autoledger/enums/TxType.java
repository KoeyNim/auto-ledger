package com.autoledger.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TxType {

	INCOME("수입"),
	EXPENSE("지출"),
	TRANSFER("이체");

	private final String displayName;

	/**
	 * 엑셀/외부 데이터에서 읽은 한글 구분 문자열을 TxType으로 변환합니다.
	 */
	public static TxType fromRawLabel(String rawLabel, TxType defaultType) {
		if (rawLabel == null || rawLabel.isBlank()) {
			return defaultType;
		}
		if (rawLabel.contains("지출") || rawLabel.contains("출금") || rawLabel.contains("결제")) {
			return EXPENSE;
		}
		if (rawLabel.contains("수입") || rawLabel.contains("입금")) {
			return INCOME;
		}
		if (rawLabel.contains("이체")) {
			return TRANSFER;
		}
		return defaultType;
	}
}
