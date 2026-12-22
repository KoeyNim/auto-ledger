package com.autoledger.enums;

import com.autoledger.entity.Category;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 시스템 최초 기동 시 생성되는 기본 카테고리 프리셋 정의
 */
@Getter
@RequiredArgsConstructor
public enum DefaultCategory {

	FOOD("식비", TxType.EXPENSE, CategoryColor.RED, 1, List.of()),
	CAFE("카페/간식", TxType.EXPENSE, CategoryColor.AMBER, 2, List.of("스타벅스", "메가커피")),
	TRANSPORT("교통/차량", TxType.EXPENSE, CategoryColor.BLUE, 3, List.of("코레일", "택시")),
	SHOPPING("쇼핑/생활", TxType.EXPENSE, CategoryColor.PURPLE, 4, List.of("쿠팡")),
	FIXED("고정지출", TxType.EXPENSE, CategoryColor.GRAY, 5, List.of()),
	SALARY("급여/수입", TxType.INCOME, CategoryColor.EMERALD, 6, List.of());

	private final String displayName;
	private final TxType txType;
	private final CategoryColor color;
	private final int sortOrder;
	private final List<String> defaultKeywords;

	public Category toEntity() {
		return Category.builder()
				.name(this.displayName)
				.txType(this.txType)
				.colorCode(this.color.getHexCode())
				.sortOrder(this.sortOrder)
				.build();
	}
}
