package com.autoledger.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum SourceType {

	EMAIL("이메일"),
	EXCEL("엑셀"),
	MANUAL("수동입력");

	private final String displayName;
}
