package com.autoledger.service;

import com.autoledger.enums.SourceType;
import jakarta.mail.BodyPart;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.MimeUtility;
import jakarta.mail.search.FlagTerm;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Properties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailSyncService {

	private final LedgerIngestService ingestService;

	@Value("${ledger.mail.imap-host:imap.naver.com}")
	private String imapHost;

	@Value("${ledger.mail.imap-port:993}")
	private String imapPort;

	@Value("${ledger.mail.username:}")
	private String username;

	@Value("${ledger.mail.password:}")
	private String password;

	public int syncFromEmail() {
		if (!StringUtils.hasText(username) || !StringUtils.hasText(password)) {
			log.info("이메일 계정(ledger.mail.username / password)이 설정되지 않아 메일 동기화를 건너뜁니다.");
			return 0;
		}

		int totalProcessed = 0;
		Properties props = new Properties();
		props.put("mail.store.protocol", "imaps");
		props.put("mail.imaps.host", imapHost);
		props.put("mail.imaps.port", imapPort);
		props.put("mail.imaps.ssl.enable", "true");
		props.put("mail.imaps.connectiontimeout", "15000");
		props.put("mail.imaps.timeout", "30000");
		props.put("mail.imaps.partialfetch", "false");

		try {
			Session session = Session.getInstance(props, null);
			try (Store store = session.getStore("imaps")) {
				store.connect(imapHost, username, password);

				try (Folder inbox = store.getFolder("INBOX")) {
					inbox.open(Folder.READ_WRITE);

					// 1차: 안 읽은(UNSEEN) 메일 검색
					Message[] unseenMessages = inbox.search(new FlagTerm(new Flags(Flags.Flag.SEEN), false));
					int matchedMailCount = 0;

					for (Message msg : unseenMessages) {
						if (isTargetMail(msg.getSubject())) {
							matchedMailCount++;
							log.info("[UNSEEN] 수집 대상 메일 발견: {}", msg.getSubject());
							int count = extractAttachmentAndProcess(msg);
							totalProcessed += count;
							if (count > 0) {
								msg.setFlag(Flags.Flag.SEEN, true);
							}
						}
					}

					// 2차: 안 읽은 대상 메일이 없거나 0건 처리된 경우 최근 메일 30개 중 대상 메일 재확인
					// (이전에 읽음 처리만 되고 첨부파일이 반영되지 않은 메일 복구용, 중복 건은 dedupHash로 자동 무시됨)
					if (matchedMailCount == 0 || totalProcessed == 0) {
						int totalMessages = inbox.getMessageCount();
						if (totalMessages > 0) {
							int start = Math.max(1, totalMessages - 29);
							Message[] recentMessages = inbox.getMessages(start, totalMessages);
							Arrays.sort(recentMessages, Comparator.comparingInt(Message::getMessageNumber).reversed());

							for (Message msg : recentMessages) {
								String subject = msg.getSubject();
								if (isTargetMail(subject)) {
									log.info("[최근 메일 재확인] 수집 대상 메일 확인: {}", subject);
									int count = extractAttachmentAndProcess(msg);
									totalProcessed += count;
									if (count > 0) {
										msg.setFlag(Flags.Flag.SEEN, true);
									}
								}
							}
						}
					}
				}
			}
		} catch (Exception e) {
			log.error("이메일 동기화 중 오류 발생", e);
		}
		return totalProcessed;
	}

	private boolean isTargetMail(String subject) {
		if (!StringUtils.hasText(subject)) {
			return false;
		}
		return subject.contains("뱅크샐러드")
				|| subject.contains("거래내역")
				|| subject.contains("토스")
				|| subject.contains("가계부")
				|| subject.contains("명세서")
				|| subject.contains("내보내기");
	}

	private int extractAttachmentAndProcess(Message message) throws Exception {
		return processPartRecursively(message);
	}

	private int processPartRecursively(Part part) throws Exception {
		int count = 0;
		String rawFileName = part.getFileName();
		if (StringUtils.hasText(rawFileName)) {
			String fileName = decodeFileName(rawFileName);
			String lower = fileName.toLowerCase();
			log.info("메일 내 파일 파트 감지: fileName={}, disposition={}, contentType={}",
					fileName, part.getDisposition(), part.getContentType());

			if (lower.endsWith(".zip") || lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
				try (InputStream is = part.getInputStream()) {
					int saved = ingestService.processFileStream(fileName, is, SourceType.EMAIL);
					log.info("첨부파일 처리 완료: {} -> 신규 {}건 저장", fileName, saved);
					count += saved;
				} catch (Exception e) {
					log.error("첨부파일 처리 실패: {}", fileName, e);
				}
				return count;
			}
		}

		if (part.isMimeType("multipart/*")) {
			Object content = part.getContent();
			if (content instanceof Multipart multipart) {
				for (int i = 0; i < multipart.getCount(); i++) {
					BodyPart bodyPart = multipart.getBodyPart(i);
					count += processPartRecursively(bodyPart);
				}
			}
		} else if (part.isMimeType("message/rfc822")) {
			Object content = part.getContent();
			if (content instanceof Part nestedPart) {
				count += processPartRecursively(nestedPart);
			}
		}
		return count;
	}

	private String decodeFileName(String rawFileName) {
		try {
			return MimeUtility.decodeText(rawFileName).trim();
		} catch (Exception e) {
			return rawFileName.trim();
		}
	}
}
