package com.autoledger.dto;

import jakarta.validation.constraints.NotNull;

public record AssignCategoryRequest(
		@NotNull Long categoryId,
		boolean registerAsRule,
		String ruleKeyword
) {
}
