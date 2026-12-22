package com.autoledger.entity;

import com.autoledger.enums.SourceType;
import com.autoledger.enums.TxType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
		name = "ledger_transaction",
		uniqueConstraints = {
			@UniqueConstraint(name = "uk_tx_dedup_hash", columnNames = "dedup_hash")
		},
		indexes = {
			@Index(name = "idx_tx_date", columnList = "tx_date"),
			@Index(name = "idx_tx_category", columnList = "category_id")
		}
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class LedgerTransaction {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long txId;

	@Column(name = "tx_date", nullable = false)
	private LocalDateTime txDate;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private TxType txType;

	@Column(nullable = false)
	private Long amount;

	@Column(nullable = false, length = 200)
	private String storeName;

	@Column(length = 100)
	private String paymentMethod;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "category_id")
	private Category category; // NULL이면 '미분류'

	@Column(length = 500)
	private String memo;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private SourceType sourceType;

	@Column(name = "dedup_hash", nullable = false, unique = true, length = 64)
	private String dedupHash;

	@Column(nullable = false, updatable = false)
	private LocalDateTime createdAt;

	@PrePersist
	protected void onCreate() {
		if (this.createdAt == null) {
			this.createdAt = LocalDateTime.now();
		}
		if (this.dedupHash == null) {
			this.dedupHash = generateHash(this.txDate, this.amount, this.storeName, this.paymentMethod);
		}
	}

	/**
	 * 중복 방지용 고유 해시 생성 유틸 메서드 (SHA-256)
	 */
	public static String generateHash(LocalDateTime date, Long amount, String storeName, String paymentMethod) {
		String raw = date.toString() + "|" + amount + "|" + storeName.trim() + "|" + Objects.toString(paymentMethod, "");
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hashBytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hashBytes);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 알고리즘을 찾을 수 없습니다.", e);
		}
	}
}
