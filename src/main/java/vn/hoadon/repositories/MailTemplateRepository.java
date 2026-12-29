package vn.hoadon.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hoadon.entity.MailTemplateEntity;

import java.util.List;

public interface MailTemplateRepository extends JpaRepository<MailTemplateEntity, Integer> {

    List<MailTemplateEntity> findByCompany_Id(Integer companyId);

    MailTemplateEntity getById(Integer id);

    @Query("SELECT t FROM MailTemplateEntity t WHERE t.key = :key AND t.company.id = :companyId AND t.system = 1 ORDER BY t.status DESC, t.id ASC")
    List<MailTemplateEntity> findCompanyTemplatesByKeyAndCompanyId(@Param("key") String key, @Param("companyId") Integer companyId);

    default MailTemplateEntity findByKeyAndCompanyId(String key, Integer companyId) {
        List<MailTemplateEntity> list = findCompanyTemplatesByKeyAndCompanyId(key, companyId);
        for (MailTemplateEntity template : list) {
            if (template.getStatus() != null && template.getStatus() == 1) {
                return template;
            }
        }
        return list.isEmpty() ? null : list.get(0);
    }

    @Query("SELECT t FROM MailTemplateEntity t WHERE t.key = :key AND t.system = 0 ORDER BY t.id ASC")
    List<MailTemplateEntity> findSystemTemplatesByKey(@Param("key") String key);

    @Query("SELECT t FROM MailTemplateEntity t WHERE t.key = :key AND t.company.id = :companyId AND t.system = 0 ORDER BY t.status DESC, t.id ASC")
    List<MailTemplateEntity> findSystemTemplatesByKeyAndCompanyId(@Param("key") String key, @Param("companyId") Integer companyId);

    default MailTemplateEntity findSystemByKey(String key) {
        List<MailTemplateEntity> list = findSystemTemplatesByKey(key);
        for (MailTemplateEntity template : list) {
            if (template.getStatus() != null && template.getStatus() == 1) {
                return template;
            }
        }
        return list.isEmpty() ? null : list.get(0);
    }

    default MailTemplateEntity findSystemByKeyAndCompanyId(String key, Integer companyId) {
        List<MailTemplateEntity> list = findSystemTemplatesByKeyAndCompanyId(key, companyId);
        for (MailTemplateEntity template : list) {
            if (template.getStatus() != null && template.getStatus() == 1) return template;
        }
        return list.isEmpty() ? null : list.get(0);
    }
}
