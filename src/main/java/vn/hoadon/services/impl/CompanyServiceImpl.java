package vn.hoadon.services.impl;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vn.hoadon.dto.company.CompanyFilterDTO;
import vn.hoadon.entity.CompanyEntity;
import vn.hoadon.entity.CompanyRegistrationRequestEntity;
import vn.hoadon.entity.UserEntity;
import vn.hoadon.messaging.MailJobMessage;
import vn.hoadon.repositories.CompanyRepository;
import vn.hoadon.repositories.CompanyRegistrationRequestRepository;
import vn.hoadon.repositories.UserRepository;
import vn.hoadon.security.UserRoles;
import vn.hoadon.services.CompanyService;
import vn.hoadon.services.MailQueueService;

import jakarta.persistence.criteria.Predicate;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.time.LocalDateTime;

@Service
public class CompanyServiceImpl implements CompanyService {

    private static final Logger log = LoggerFactory.getLogger(CompanyServiceImpl.class);

    private final CompanyRepository repo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CompanyRegistrationRequestRepository registrationRequestRepository;

    @Autowired
    private MailQueueService mailQueueService;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    public CompanyServiceImpl(CompanyRepository repo) {
        this.repo = repo;
    }
  
    @Override
    public Page<CompanyEntity> list(CompanyFilterDTO filter, Pageable pageable) {
        Specification<CompanyEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (filter != null) {
                if (filter.getStatus() != null) {
                    predicates.add(cb.equal(root.get("status"), filter.getStatus()));
                }

                if (filter.getKeyword() != null && !filter.getKeyword().isEmpty()) {
                    String like = "%" + filter.getKeyword() + "%";
                    predicates.add(cb.or(
                        cb.like(root.get("domain"), like),
                        cb.like(root.get("taxcode"), like),
                        cb.like(root.get("name"), like),
                        cb.like(root.get("address"), like)
                    ));
                }

                if (filter.getCompanyId() != null) {
                    predicates.add(cb.equal(root.get("id"), filter.getCompanyId()));
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return repo.findAll(spec, pageable);
    }

    @Override
    @Transactional
    public CompanyEntity saveOrUpdate(CompanyEntity company) {
        if (company.getId() == null) {
            throw new IllegalArgumentException("Không thể tạo công ty trực tiếp; doanh nghiệp phải hoàn tất xác thực email và tờ khai đăng ký");
        }

        CompanyEntity existing = repo.findById(company.getId())
                .orElseThrow(() -> new RuntimeException("Company not found"));

        if (company.getTaxcode() != null) {
            String taxcode = normalizeTaxcode(company.getTaxcode());
            if (repo.existsByTaxcodeAndStatusInAndIdNot(taxcode, List.of(0, 1), existing.getId())) {
                throw new IllegalArgumentException("Mã số thuế đã được sử dụng");
            }
            existing.setTaxcode(taxcode);
        }
        if (company.getEmail() != null) existing.setEmail(company.getEmail());
        if (company.getHotline() != null) existing.setHotline(company.getHotline());
        if (company.getStatus() != null) {
            if (Integer.valueOf(1).equals(company.getStatus())
                    && (existing.getActivatedAt() == null || !Integer.valueOf(1).equals(existing.getStatus()))) {
                throw new IllegalArgumentException("Chỉ được kích hoạt từ kết quả chấp nhận tờ khai");
            }
            if (Integer.valueOf(0).equals(company.getStatus())) {
                existing.setStatus(0);
            } else if (!Integer.valueOf(1).equals(company.getStatus())) {
                throw new IllegalArgumentException("Trạng thái công ty không hợp lệ");
            }
        }
        if (company.getName() != null) existing.setName(company.getName());
        if (company.getAddress() != null) existing.setAddress(company.getAddress());

        return repo.save(existing);
    }
    
    @Override
    public void updateStatus(Long id, Integer status) {
        CompanyEntity existing = repo.findById(id)
                .orElseThrow(() -> new RuntimeException("Company not found"));
        if (Long.valueOf(1L).equals(id)) {
            throw new IllegalArgumentException("Không thể thay đổi trạng thái công ty hệ thống");
        }
        if (Integer.valueOf(1).equals(status)) {
            if (existing.getActivatedAt() == null || !Integer.valueOf(1).equals(existing.getStatus())) {
                throw new IllegalArgumentException("Chỉ được kích hoạt từ kết quả chấp nhận tờ khai");
            }
            return;
        }
        if (Integer.valueOf(0).equals(status)) {
            existing.setStatus(0);
        } else {
            throw new IllegalArgumentException("Trạng thái công ty không hợp lệ");
        }
        repo.save(existing);
    }

    private String generatePrefix() {
        String prefix;
        do {
            prefix = "HD" + System.currentTimeMillis();
        } while (repo.existsByPrefix(prefix));
        return prefix;
    }

    @Override
    public Optional<CompanyEntity> findById(Long id) {
        return repo.findById(id);
    }

    @Override
    public void delete(Long id) {
        repo.deleteById(id);
    }

    private Optional<UserEntity> findCompanyAdmin(Long companyId) {
        if (companyId == null) return Optional.empty();
        List<UserEntity> users = userRepository.findByCompanyId(companyId);
        if (users == null) return Optional.empty();
        int expectedRole = Long.valueOf(1L).equals(companyId)
                ? UserRoles.SYSTEM_ADMIN
                : UserRoles.COMPANY_MANAGER;
        return users.stream()
                .filter(u -> u != null && Integer.valueOf(expectedRole).equals(u.getRole()))
                .findFirst();
    }

    private String expectedUsername(Long userId) {
        return userId == null ? null : "cp-" + userId;
    }

    private String generateTemporaryUsername() {
        String username;
        do {
            username = "tmp-" + System.nanoTime();
        } while (userRepository.existsByUsername(username));
        return username;
    }

    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String DIGIT = "23456789";
    private static final String SYM = "!@#$%^&*()-_=+[]{}:;,./?";
    private static final SecureRandom RNG = new SecureRandom();
    private String generateStrongPassword(int length) {
        String all = LOWER + UPPER + DIGIT + SYM;
        StringBuilder sb = new StringBuilder(length);
        sb.append(LOWER.charAt(RNG.nextInt(LOWER.length())));
        sb.append(UPPER.charAt(RNG.nextInt(UPPER.length())));
        sb.append(DIGIT.charAt(RNG.nextInt(DIGIT.length())));
        sb.append(SYM.charAt(RNG.nextInt(SYM.length())));
        for (int i = sb.length(); i < length; i++) {
            sb.append(all.charAt(RNG.nextInt(all.length())));
        }
        char[] arr = sb.toString().toCharArray();
        for (int i = arr.length - 1; i > 0; i--) {
            int j = RNG.nextInt(i + 1);
            char t = arr[i];
            arr[i] = arr[j];
            arr[j] = t;
        }
        return new String(arr);
    }

    @Override
    @Transactional
    public RegistrationCompletion completeRegistration(CompanyRegistrationRequestEntity request, LocalDateTime now) {
        if (request == null || request.getId() == null) {
            throw new IllegalArgumentException("Hồ sơ đăng ký không hợp lệ");
        }
        String taxcode = normalizeTaxcode(request.getTaxcode());
        CompanyEntity existing = repo.findByTaxcodeOrderByIdDesc(taxcode).stream()
                .filter(item -> Integer.valueOf(0).equals(item.getStatus())
                        || Integer.valueOf(1).equals(item.getStatus()))
                .findFirst().orElse(null);
        if (existing != null) {
            if (request.getCompanyId() != null && request.getCompanyId().equals(existing.getId())) {
                return new RegistrationCompletion(existing, findCompanyAdmin(existing.getId()).map(UserEntity::getUsername).orElse(null));
            }
            throw new IllegalArgumentException("Mã số thuế đã được sử dụng");
        }

        CompanyEntity company = new CompanyEntity();
        company.setPrefix(generatePrefix());
        company.setName(request.getCompanyName());
        company.setTaxcode(taxcode);
        company.setAddress(request.getAddress());
        company.setEmail(request.getEmail());
        company.setHotline(request.getPhone());
        company.setContactName(request.getContactName());
        company.setContactPhone(request.getPhone());
        company.setStatus(2);
        company.setActivatedAt(null);
        company = repo.saveAndFlush(company);

        String rawPassword = generateStrongPassword(14);
        UserEntity admin = new UserEntity();
        admin.setCompanyId(company.getId());
        admin.setUsername(generateTemporaryUsername());
        admin.setName(firstNotBlank(request.getContactName(), "Admin"));
        admin.setEmail(request.getEmail());
        admin.setPhone(request.getPhone());
        admin.setRole(UserRoles.COMPANY_MANAGER);
        admin.setAdminPassword(null);
        admin.setStatus((byte) 1);
        admin.setPassword(passwordEncoder.encode(rawPassword));
        admin = userRepository.saveAndFlush(admin);
        admin.setUsername(expectedUsername(admin.getId()));
        admin = userRepository.saveAndFlush(admin);

        request.setTaxcode(taxcode);
        request.setCompanyId(company.getId());
        request.setStatus(1);
        request.setEmailVerifiedAt(now);
        request.setOtpHash(null);
        request.setOtpExpiresAt(null);
        request.setResendAvailableAt(null);
        enqueueLoginInfoMail(admin, company, request.getEmail(), rawPassword);
        return new RegistrationCompletion(company, admin.getUsername());
    }

    @Override
    @Transactional
    public boolean activateAfterTaxAcceptance(Long companyId, Long registerInvoiceId) {
        if (companyId == null || registerInvoiceId == null || Long.valueOf(1L).equals(companyId)) return false;
        CompanyEntity company = repo.lockById(companyId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy công ty nhận kết quả tờ khai"));
        if (Integer.valueOf(1).equals(company.getStatus())) return false;
        if (!Integer.valueOf(2).equals(company.getStatus()) || company.getDeletedAt() != null) {
            throw new IllegalArgumentException("Công ty không ở trạng thái chờ xác nhận");
        }
        company.setStatus(1);
        company.setActivatedAt(LocalDateTime.now());
        repo.save(company);
        registrationRequestRepository.findFirstByCompanyIdOrderByIdDesc(company.getId()).ifPresent(request -> {
            request.setStatus(3);
            registrationRequestRepository.save(request);
        });
        List<CompanyEntity> pendingDuplicates = repo.findByTaxcodeAndStatusAndIdNot(
                normalizeTaxcode(company.getTaxcode()), 2, company.getId());
        for (CompanyEntity duplicate : pendingDuplicates) {
            duplicate.setStatus(-1);
            repo.save(duplicate);
            registrationRequestRepository.findFirstByCompanyIdOrderByIdDesc(duplicate.getId()).ifPresent(request -> {
                request.setStatus(2);
                registrationRequestRepository.save(request);
            });
        }
        return true;
    }

    private String normalizeTaxcode(String taxcode) {
        return taxcode == null ? null : taxcode.trim().replaceAll("\\s+", "").toUpperCase();
    }

    private void enqueueLoginInfoMail(UserEntity admin, CompanyEntity company, String toEmail, String rawPassword) {
        String companyName = firstNotBlank(company.getName(), company.getContactName(), admin.getUsername(), "");
        if (companyName == null) companyName = "";
        String registeredCompanyName = firstNotBlank(company.getName());
        Map<String, String> vars = new HashMap<>();
        vars.put("SUBJECT", "Thông tin tài khoản quản trị hệ thống hóa đơn");
        vars.put("NAME", companyName);
        vars.put("CUS_NAME", companyName);
        vars.put("COMPANY", registeredCompanyName != null ? registeredCompanyName : "");
        vars.put("CUS_COM_NAME", vars.get("COMPANY"));
        vars.put("COM_NAME", resolveLoginMailSenderCompanyName());
        vars.put("LINK", buildLoginLink());
        vars.put("USERNAME", admin.getUsername() != null ? admin.getUsername() : "");
        vars.put("PASSWORD", rawPassword != null ? rawPassword : "");

        MailJobMessage msg = new MailJobMessage();
        msg.setTemplateKey("LOGIN_INFO_MAIL");
        msg.setCompanyId(company.getId());
        msg.setToEmail(toEmail.trim());
        msg.setToName(companyName);
        msg.setVariables(vars);
        mailQueueService.enqueue(msg);
    }

    private String resolveLoginMailSenderCompanyName() {
        return repo.findById(1L)
                .map(CompanyEntity::getName)
                .filter(name -> name != null && !name.isBlank())
                .orElse("");
    }

    private String buildLoginLink() {
        return frontendUrl.trim().replaceAll("/+$", "") + "/auth/login";
    }

    private String firstNotBlank(String... values) {
        if (values == null) return null;
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
