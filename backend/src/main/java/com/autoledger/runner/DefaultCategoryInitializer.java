package com.autoledger.runner;

import com.autoledger.entity.Category;
import com.autoledger.entity.CategoryRule;
import com.autoledger.enums.DefaultCategory;
import com.autoledger.repository.CategoryRepository;
import com.autoledger.repository.CategoryRuleRepository;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 최초 기동 시 기본 카테고리 및 자동 분류 규칙(마스터 데이터)을 생성합니다.
 */
@Slf4j
@Order(1)
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ledger.init", name = "default-categories-enabled", havingValue = "true", matchIfMissing = true)
public class DefaultCategoryInitializer implements ApplicationRunner {

	private final CategoryRepository categoryRepository;
	private final CategoryRuleRepository categoryRuleRepository;

	@Override
	public void run(ApplicationArguments args) {
		if (categoryRepository.count() > 0) {
			return;
		}
		log.info("기본 카테고리 및 자동 분류 규칙 초기 데이터를 생성합니다.");

		List<CategoryRule> defaultRules = new ArrayList<>();
		for (DefaultCategory preset : DefaultCategory.values()) {
			Category savedCategory = categoryRepository.save(preset.toEntity());
			for (String keyword : preset.getDefaultKeywords()) {
				defaultRules.add(CategoryRule.builder()
						.keyword(keyword)
						.category(savedCategory)
						.priority(10)
						.build());
			}
		}

		if (!defaultRules.isEmpty()) {
			categoryRuleRepository.saveAll(defaultRules);
		}
	}
}
