package com.autoledger.dto;

import com.autoledger.entity.Category;
import com.autoledger.enums.TxType;

public record CategoryDto(
		Long categoryId,
		String name,
		TxType txType,
		String colorCode,
		Integer sortOrder
) {
	public static CategoryDto from(Category category) {
		if (category == null) {
			return null;
		}
		return new CategoryDto(
				category.getCategoryId(),
				category.getName(),
				category.getTxType(),
				category.getColorCode(),
				category.getSortOrder()
		);
	}
}
