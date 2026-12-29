package vn.hoadon.services.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import vn.hoadon.entity.MailJobEntity;
import vn.hoadon.entity.MailTemplateEntity;
import vn.hoadon.messaging.MailJobMessage;
import vn.hoadon.repositories.MailJobRepository;
import vn.hoadon.repositories.MailTemplateRepository;
import vn.hoadon.services.MailQueueService;
import vn.hoadon.util.SystemMail;
import vn.hoadon.util.AesEncryptor;

import java.util.Map;

/**
 * Hàng đợi mail lưu bằng cơ sở dữ liệu.
 * Job được lưu vào bảng mail_jobs, DbMailQueueWorker quét và xử lý mỗi 5 giây.
 */
@Service
public class MailQueueServiceImpl implements MailQueueService {

    private static final Logger log = LoggerFactory.getLogger(MailQueueServiceImpl.class);

    @Autowired private MailJobRepository mailJobRepository;
    @Autowired private MailTemplateRepository mailTemplateRepository;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AesEncryptor aesEncryptor;

    @Override
    public void enqueue(MailJobMessage message) {
        try {
            if (message == null || message.getTemplateKey() == null || message.getToEmail() == null) {
                throw new IllegalArgumentException("Thiếu dữ liệu email");
            }
            Long jobCompanyId = resolveJobCompanyId(message);
            if (message != null && SystemMail.usesCompanyOne(message.getTemplateKey())) {
                message.setCompanyId(jobCompanyId);
            }
            if (SystemMail.usesCompanyOne(message.getTemplateKey()) && resolveTemplate(message) == null) {
                throw new IllegalStateException("Chưa cấu hình template email " + message.getTemplateKey()
                        + " đang hoạt động cho company_id=1");
            }
            MailJobMessage storedMessage = copyMessage(message);
            protectSensitiveVariables(storedMessage);
            String payload = objectMapper.writeValueAsString(storedMessage);
            long now = System.currentTimeMillis();
            MailJobEntity job = new MailJobEntity();
            job.setPayload(payload);
            job.setInvoiceId(storedMessage.getInvoiceId());
            job.setCompanyId(jobCompanyId);
            job.setTemplateKey(message.getTemplateKey());
            job.setToEmail(message.getToEmail());
            job.setToName(message.getToName());
            job.setSubject(resolveSubject(message));
            job.setShowHistory(shouldShowHistory(message.getTemplateKey()));
            job.setStatus("queued");
            job.setAvailableAt(now);
            job.setCreatedAt(now);
            job.setUpdatedAt(now);
            mailJobRepository.save(job);
            log.info("[MailQueue] Job saved to DB: template={}, to={}", message.getTemplateKey(), message.getToEmail());
        } catch (Exception e) {
            log.error("[MailQueue] Failed to save job: {}", e.getMessage(), e);
            throw new RuntimeException("Không thể đưa email vào hàng đợi", e);
        }
    }

    static Long resolveJobCompanyId(MailJobMessage message) {
        if (message == null) return null;
        return SystemMail.resolveCompanyId(message.getTemplateKey(), message.getCompanyId());
    }

    private String resolveSubject(MailJobMessage message) {
        if (message == null) return null;

        MailTemplateEntity tpl = resolveTemplate(message);
        if (tpl != null && tpl.getTitle() != null && !tpl.getTitle().isBlank()) {
            return interpolateTemplate(tpl.getTitle(), message.getVariables());
        }

        if (message.getVariables() != null) {
            return message.getVariables().get("SUBJECT");
        }
        return null;
    }

    static String interpolateTemplate(String template, Map<String, String> vars) {
        if (template == null) return null;
        if (vars == null || vars.isEmpty()) return template;
        String result = template;
        for (Map.Entry<String, String> entry : vars.entrySet()) {
            String value = entry.getValue() != null ? entry.getValue() : "";
            result = result.replace("[" + entry.getKey() + "]", value)
                    .replace("{{" + entry.getKey() + "}}", value);
        }
        return result;
    }

    private boolean shouldShowHistory(String templateKey) {
        return !"LOGIN_INFO_MAIL".equals(templateKey)
                && !"RESET_PASSWORD_MAIL".equals(templateKey);
    }

    private MailTemplateEntity resolveTemplate(MailJobMessage message) {
        if (message.getTemplateKey() == null || message.getTemplateKey().isBlank()) return null;

        Long companyId = SystemMail.resolveCompanyId(message.getTemplateKey(), message.getCompanyId());
        if (companyId != null) {
            MailTemplateEntity tpl = mailTemplateRepository.findByKeyAndCompanyId(
                    message.getTemplateKey(), companyId.intValue());
            if (tpl != null && tpl.getStatus() != null && tpl.getStatus() == 1) {
                return tpl;
            }
        }

        MailTemplateEntity sysTpl = SystemMail.usesCompanyOne(message.getTemplateKey())
                ? mailTemplateRepository.findSystemByKeyAndCompanyId(message.getTemplateKey(), 1)
                : mailTemplateRepository.findSystemByKey(message.getTemplateKey());
        if (sysTpl != null && sysTpl.getStatus() != null && sysTpl.getStatus() == 1) {
            return sysTpl;
        }
        return null;
    }

    private MailJobMessage copyMessage(MailJobMessage source) {
        MailJobMessage copy = new MailJobMessage();
        copy.setTemplateKey(source.getTemplateKey());
        copy.setCompanyId(source.getCompanyId());
        copy.setInvoiceId(source.getInvoiceId());
        copy.setToEmail(source.getToEmail());
        copy.setToName(source.getToName());
        copy.setVariables(source.getVariables() == null ? null : new java.util.HashMap<>(source.getVariables()));
        return copy;
    }

    private void protectSensitiveVariables(MailJobMessage message) {
        if (!"REGISTER_OTP_MAIL".equals(message.getTemplateKey())
                && !"LOGIN_INFO_MAIL".equals(message.getTemplateKey())) return;
        if (message.getVariables() == null) return;
        for (String key : new String[]{"OTP", "PASSWORD"}) {
            String value = message.getVariables().get(key);
            if (value != null && !value.isBlank() && !value.startsWith("ENC:")) {
                message.getVariables().put(key, "ENC:" + aesEncryptor.encrypt(value));
            }
        }
    }
}
