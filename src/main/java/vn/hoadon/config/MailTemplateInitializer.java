package vn.hoadon.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.hoadon.entity.CompanyEntity;
import vn.hoadon.entity.MailTemplateEntity;
import vn.hoadon.repositories.CompanyRepository;
import vn.hoadon.repositories.MailTemplateRepository;

@Component
@Order(20)
public class MailTemplateInitializer implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(MailTemplateInitializer.class);
    private static final String OTP_KEY = "REGISTER_OTP_MAIL";

    private final CompanyRepository companyRepository;
    private final MailTemplateRepository mailTemplateRepository;

    public MailTemplateInitializer(CompanyRepository companyRepository,
                                   MailTemplateRepository mailTemplateRepository) {
        this.companyRepository = companyRepository;
        this.mailTemplateRepository = mailTemplateRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        CompanyEntity systemCompany = companyRepository.findById(1L).orElse(null);
        if (systemCompany == null) {
            log.warn("Không thể khởi tạo mẫu email đăng ký vì chưa có company_id=1");
            return;
        }
        if (mailTemplateRepository.findSystemByKeyAndCompanyId(OTP_KEY, 1) != null) return;

        MailTemplateEntity template = new MailTemplateEntity();
        template.setCompany(systemCompany);
        template.setKey(OTP_KEY);
        template.setTitle("Mã xác thực đăng ký tài khoản");
        template.setStatus((byte) 1);
        template.setSystem((byte) 0);
        template.setContent("""
                <p>Xin chào [NAME],</p>
                <p>Mã xác thực đăng ký tài khoản của Quý doanh nghiệp là:</p>
                <p><strong>[OTP]</strong></p>
                <p>Mã có hiệu lực trong [EXPIRE_MINUTES] phút kể từ khi được tạo.</p>
                <p>Vui lòng không chia sẻ mã xác thực với bất kỳ ai.</p>
                <p>Nếu không yêu cầu đăng ký, Quý doanh nghiệp có thể bỏ qua email này.</p>
                """);
        mailTemplateRepository.save(template);
    }
}
