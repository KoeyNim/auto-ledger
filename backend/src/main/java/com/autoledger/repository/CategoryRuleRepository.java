package com.autoledger.repository;

import com.autoledger.entity.CategoryRule;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRuleRepository extends JpaRepository<CategoryRule, Long> {

	@Query("SELECT r FROM CategoryRule r JOIN FETCH r.category ORDER BY r.priority ASC, r.ruleId ASC")
	List<CategoryRule> findAllByOrderByPriorityAsc();

	boolean existsByKeyword(String keyword);
}
