package com.autoledger.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CategoryColor {

	RED("#EF4444"),
	AMBER("#F59E0B"),
	BLUE("#3B82F6"),
	PURPLE("#8B5CF6"),
	GRAY("#6B7280"),
	EMERALD("#10B981"),
	PINK("#EC4899"),
	TEAL("#14B8A6");

	private final String hexCode;
}
