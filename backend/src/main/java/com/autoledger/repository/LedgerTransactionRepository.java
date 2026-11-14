package com.autoledger.repository;

import com.autoledger.entity.Category;
import com.autoledger.entity.LedgerTransaction;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LedgerTransactionRepository extends JpaRepository<LedgerTransaction, Long> {

	// 전달받은 해시 목록 중 이미 DB에 존재하는 해시만 조회 (중복 체크용)
	@Query("SELECT t.dedupHash FROM LedgerTransaction t WHERE t.dedupHash IN :hashes")
	Set<String> findExistingHashes(@Param("hashes") Collection<String> hashes);

	// 월별 내역 조회 (카테고리 Fetch Join으로 N+1 방지)
	@Query("SELECT t FROM LedgerTransaction t LEFT JOIN FETCH t.category "
			+ "WHERE t.txDate >= :start AND t.txDate < :end ORDER BY t.txDate DESC, t.txId DESC")
	List<LedgerTransaction> findMonthlyTransactions(
			@Param("start") LocalDateTime start,
			@Param("end") LocalDateTime end
	);

	// 가맹점명이 같은 미분류 내역들을 한 번에 특정 카테고리로 일괄 업데이트
	@Modifying(clearAutomatically = true)
	@Query("UPDATE LedgerTransaction t SET t.category = :category "
			+ "WHERE t.category IS NULL AND t.storeName LIKE CONCAT('%', :keyword, '%')")
	int bulkUpdateCategoryByKeyword(
			@Param("keyword") String keyword,
			@Param("category") Category category
	);
}
