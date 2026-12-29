package vn.hoadon.controllers.admin;

import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hoadon.controllers.base.BaseController;
import vn.hoadon.entity.CompanyRegistrationRequestEntity;
import vn.hoadon.repositories.CompanyRegistrationRequestRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/administrator/company-registration")
public class CompanyRegistrationRequestController extends BaseController {

    private static final Logger log = LoggerFactory.getLogger(CompanyRegistrationRequestController.class);

    @Autowired private CompanyRegistrationRequestRepository repository;

    @PostMapping("/list")
    public ResponseEntity<?> list(@RequestBody(required = false) FilterDTO filter,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "10") int size) {
        permission("company-list");
        try {
            Specification<CompanyRegistrationRequestEntity> spec = (root, query, cb) -> {
                List<Predicate> predicates = new ArrayList<>();
                if (filter != null) {
                    if (filter.getStatus() != null) {
                        predicates.add(cb.equal(root.get("status"), filter.getStatus()));
                    }
                    if (filter.getKeyword() != null && !filter.getKeyword().isBlank()) {
                        String like = "%" + filter.getKeyword().trim() + "%";
                        predicates.add(cb.or(
                                cb.like(root.get("companyName"), like),
                                cb.like(root.get("taxcode"), like),
                                cb.like(root.get("email"), like)
                        ));
                    }
                }
                return cb.and(predicates.toArray(new Predicate[0]));
            };

            Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
            return ResponseEntity.ok(repository.findAll(spec, pageable));
        } catch (Exception e) {
            log.error("Không thể tải danh sách đăng ký", e);
            return ResponseEntity.status(500).body(Map.of("message", "Không thể tải danh sách đăng ký"));
        }
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<?> approve(@PathVariable Long id) {
        return ResponseEntity.status(410).body(Map.of(
                "message", "Đường duyệt thủ công đã bị vô hiệu hóa. Doanh nghiệp phải xác thực email bằng OTP."));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<?> reject(@PathVariable Long id, @RequestBody(required = false) RejectDTO dto) {
        return ResponseEntity.status(410).body(Map.of(
                "message", "Đường xử lý thủ công đã bị vô hiệu hóa. Hồ sơ được xử lý theo xác thực OTP."));
    }

    public static class FilterDTO {
        private String keyword;
        private Integer status;

        public String getKeyword() { return keyword; }
        public void setKeyword(String keyword) { this.keyword = keyword; }
        public Integer getStatus() { return status; }
        public void setStatus(Integer status) { this.status = status; }
    }

    public static class RejectDTO {
        private String note;

        public String getNote() { return note; }
        public void setNote(String note) { this.note = note; }
    }

}
