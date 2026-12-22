package com.autoledger.runner;

import com.autoledger.service.MailSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 서버 기동 시 IMAP 메일함에서 미수집 거래내역을 자동으로 수집합니다.
 * ledger.mail.enabled=true 로 설정된 경우에만 실행됩니다.
 */
@Slf4j
@Order(3)
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ledger.mail", name = "enabled", havingValue = "true")
public class StartupMailSyncRunner implements ApplicationRunner {

	private final MailSyncService mailSyncService;

	@Override
	public void run(ApplicationArguments args) {
		log.info("=== 로컬 가계부 서버 기동: 미수집 이메일 거래내역 확인 시작 ===");
		int count = mailSyncService.syncFromEmail();
		log.info("=== 기동 시 이메일 자동 수집 완료 (반영 건수: {}건) ===", count);
	}
}
