package vn.hoadon.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hoadon.entity.CompanyEntity;
import vn.hoadon.entity.RegisterInvoiceEntity;
import vn.hoadon.entity.UserEntity;
import vn.hoadon.repositories.CompanyRegistrationRequestRepository;
import vn.hoadon.repositories.CompanyRepository;
import vn.hoadon.repositories.HashInvoiceRepository;
import vn.hoadon.repositories.InvoicePackagePurchaseRepository;
import vn.hoadon.repositories.BuyInvoiceRepository;
import vn.hoadon.repositories.LoginSessionRepository;
import vn.hoadon.repositories.MailJobRepository;
import vn.hoadon.repositories.RegisterInvoiceRepository;
import vn.hoadon.repositories.UserRepository;

import java.time.LocalDateTime;
import java.util.List;

/** Dọn hồ sơ đăng ký chưa được CQT chấp nhận sau thời hạn; mặc định tắt và dry-run. */
@Service
public class OnboardingCleanupService {
    private static final Logger log = LoggerFactory.getLogger(OnboardingCleanupService.class);

    private final CompanyRepository companyRepository;
    private final CompanyRegistrationRequestRepository requestRepository;
    private final RegisterInvoiceRepository registerInvoiceRepository;
    private final HashInvoiceRepository hashInvoiceRepository;
    private final UserRepository userRepository;
    private final LoginSessionRepository loginSessionRepository;
    private final MailJobRepository mailJobRepository;
    private final InvoicePackagePurchaseRepository purchaseRepository;
    private final BuyInvoiceRepository buyInvoiceRepository;

    @Value("${onboarding.cleanup.enabled:false}")
    private boolean enabled;
    @Value("${onboarding.cleanup.dry-run:true}")
    private boolean dryRun;

    public OnboardingCleanupService(CompanyRepository companyRepository,
                                    CompanyRegistrationRequestRepository requestRepository,
                                    RegisterInvoiceRepository registerInvoiceRepository,
                                    HashInvoiceRepository hashInvoiceRepository,
                                    UserRepository userRepository,
                                    LoginSessionRepository loginSessionRepository,
                                    MailJobRepository mailJobRepository,
                                    InvoicePackagePurchaseRepository purchaseRepository,
                                    BuyInvoiceRepository buyInvoiceRepository) {
        this.companyRepository = companyRepository;
        this.requestRepository = requestRepository;
        this.registerInvoiceRepository = registerInvoiceRepository;
        this.hashInvoiceRepository = hashInvoiceRepository;
        this.userRepository = userRepository;
        this.loginSessionRepository = loginSessionRepository;
        this.mailJobRepository = mailJobRepository;
        this.purchaseRepository = purchaseRepository;
        this.buyInvoiceRepository = buyInvoiceRepository;
    }

    @Scheduled(fixedDelayString = "${onboarding.cleanup.fixed-delay-ms:900000}")
    @Transactional
    public void cleanupExpiredOnboarding() {
        if (!enabled) return;
        LocalDateTime now = LocalDateTime.now();
        List<CompanyEntity> companies = companyRepository
                .findByStatusAndActivationDeadlineLessThanEqual(2, now);
        for (CompanyEntity candidate : companies) cleanup(candidate.getId(), now);
    }

    private void cleanup(Long companyId, LocalDateTime now) {
        CompanyEntity company = companyRepository.lockById(companyId).orElse(null);
        if (company == null || !Integer.valueOf(2).equals(company.getStatus())
                || company.getDeletedAt() != null || company.getActivationDeadline() == null
                || company.getActivationDeadline().isAfter(now) || Long.valueOf(1L).equals(company.getId())) return;

        List<RegisterInvoiceEntity> registers = registerInvoiceRepository.findByCompanyIdOrderByCreatedAtDesc(companyId);
        boolean hasTaxResponse = registers.stream().anyMatch(item -> item.getStatus() != null && item.getStatus() >= 2);
        if (hasTaxResponse) {
            log.warn("ONBOARDING_CLEANUP_SKIPPED companyId={} reason=tax-response-exists", companyId);
            return;
        }
        if (purchaseRepository.existsByCompanyId(companyId) || buyInvoiceRepository.existsByCompanyId(companyId)) {
            log.warn("ONBOARDING_CLEANUP_SKIPPED companyId={} reason=payment-record-exists", companyId);
            return;
        }
        List<UserEntity> users = userRepository.findByCompanyId(companyId);
        List<Long> userIds = users.stream().map(UserEntity::getId).toList();
        log.info("ONBOARDING_CLEANUP_CANDIDATE companyId={} users={} registers={} dryRun={}",
                companyId, users.size(), registers.size(), dryRun);
        if (dryRun) return;

        if (!userIds.isEmpty()) loginSessionRepository.deleteByUserIdIn(userIds);
        hashInvoiceRepository.deleteByCompanyId(companyId);
        registerInvoiceRepository.deleteByCompanyId(companyId);
        requestRepository.deleteByCompanyId(companyId);
        mailJobRepository.deleteByCompanyId(companyId);
        userRepository.deleteByCompanyId(companyId);
        companyRepository.delete(company);
        companyRepository.flush();
        log.warn("ONBOARDING_CLEANUP_DELETED companyId={}", companyId);
    }
}
