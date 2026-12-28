package vn.hoadon.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hoadon.entity.InvoiceEntity;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<InvoiceEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InvoiceEntity i where i.id = :id")
    Optional<InvoiceEntity> lockDocumentById(@Param("id") Long id);

    @Query("SELECT i FROM InvoiceEntity i WHERE (:companyId IS NULL OR i.companyId = :companyId) AND (:q IS NULL OR LOWER(i.name) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.code) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.lookupCode) LIKE LOWER(CONCAT('%', :q, '%'))) AND (:status IS NULL OR i.status = :status)")
    Page<InvoiceEntity> search(@Param("companyId") Long companyId, @Param("q") String q, @Param("status") Short status, Pageable pageable);

    @Query("SELECT i FROM InvoiceEntity i WHERE (:companyId IS NULL OR i.companyId = :companyId) AND (:q IS NULL OR LOWER(i.name) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.code) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.lookupCode) LIKE LOWER(CONCAT('%', :q, '%'))) AND (:status IS NULL OR i.status = :status) AND (:date IS NULL OR i.dateExport = :date)")
    Page<InvoiceEntity> search(@Param("companyId") Long companyId, @Param("q") String q, @Param("status") Short status, @Param("date") java.time.LocalDate date, Pageable pageable);

    @Query("SELECT i FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id " +
            "WHERE (:companyId IS NULL OR i.companyId = :companyId) " +
            "AND (:category IS NULL OR f.category = :category) " +
            "AND (:q IS NULL OR LOWER(i.name) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.code) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.lookupCode) LIKE LOWER(CONCAT('%', :q, '%'))) " +
            "AND (:status IS NULL OR i.status = :status) " +
            "AND (:date IS NULL OR i.dateExport = :date)")
    Page<InvoiceEntity> searchByCategory(@Param("companyId") Long companyId,
                                         @Param("category") Integer category,
                                         @Param("q") String q,
                                         @Param("status") Short status,
                                         @Param("date") java.time.LocalDate date,
                                         Pageable pageable);

    @Query("SELECT i FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id " +
            "WHERE (:companyId IS NULL OR i.companyId = :companyId) " +
            "AND f.category = :category " +
            "AND (:stockIssueType IS NULL OR i.stockIssueType = :stockIssueType) " +
            "AND (:q IS NULL OR LOWER(i.name) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.code) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.lookupCode) LIKE LOWER(CONCAT('%', :q, '%'))) " +
            "AND (:status IS NULL OR i.status = :status) " +
            "AND (:date IS NULL OR i.dateExport = :date)")
    Page<InvoiceEntity> searchByCategoryAndStockIssueType(@Param("companyId") Long companyId,
                                                           @Param("category") Integer category,
                                                           @Param("stockIssueType") Integer stockIssueType,
                                                           @Param("q") String q,
                                                           @Param("status") Short status,
                                                           @Param("date") java.time.LocalDate date,
                                                           Pageable pageable);

    @Query("SELECT i FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id " +
            "WHERE (:companyId IS NULL OR i.companyId = :companyId) " +
            "AND (:category IS NULL OR (:category = 0 AND f.category IN (1, 2)) OR f.category = :category) " +
            "AND i.status > 2 " +
            "AND (:q IS NULL OR LOWER(i.name) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.codeCqt) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(i.lookupCode) LIKE LOWER(CONCAT('%', :q, '%'))) " +
            "AND (:fromDate IS NULL OR i.dateExport >= :fromDate) " +
            "AND (:toDate IS NULL OR i.dateExport <= :toDate) " +
            "AND (:no IS NULL OR i.no = :no)")
    Page<InvoiceEntity> searchReleasedForErrorMessage(@Param("companyId") Long companyId,
                                                      @Param("category") Integer category,
                                                      @Param("q") String q,
                                                      @Param("fromDate") java.time.LocalDate fromDate,
                                                      @Param("toDate") java.time.LocalDate toDate,
                                                      @Param("no") Integer no,
                                                      Pageable pageable);

    boolean existsByIdAttr(String idAttr);
    boolean existsByLookupCode(String lookupCode);
    boolean existsByFormId(Integer formId);

    @Query("SELECT MAX(i.no) FROM InvoiceEntity i WHERE i.companyId = :companyId AND i.formId = :formId")
    Integer findMaxNoByCompanyIdAndFormId(@Param("companyId") Integer companyId, @Param("formId") Integer formId);

    java.util.Optional<InvoiceEntity> findByLookupCode(String lookupCode);

    java.util.Optional<InvoiceEntity> findFirstByCompanyIdAndNoOrderByIdDesc(Integer companyId, Integer no);

    @Query("SELECT i FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id " +
            "WHERE i.companyId = :companyId AND i.no = :no AND f.category = :category " +
            "ORDER BY i.id DESC")
    java.util.Optional<InvoiceEntity> findFirstByCompanyIdAndNoAndCategoryOrderByIdDesc(
            @Param("companyId") Integer companyId,
            @Param("no") Integer no,
            @Param("category") Integer category);

    @Query("SELECT i FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id "
            + "WHERE i.companyId = :companyId AND i.no = :no AND f.category = :category "
            + "AND i.stockIssueType = :stockIssueType ORDER BY i.id DESC")
    java.util.Optional<InvoiceEntity> findFirstByCompanyIdAndNoAndCategoryAndStockIssueTypeOrderByIdDesc(
            @Param("companyId") Integer companyId,
            @Param("no") Integer no,
            @Param("category") Integer category,
            @Param("stockIssueType") Integer stockIssueType);

    List<InvoiceEntity> findByCode(String code);

    Optional<InvoiceEntity> findFirstByCodeAndCompanyIdOrderByIdDesc(String code, Integer companyId);

    @Query("SELECT i FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id " +
            "WHERE (:companyId IS NULL OR i.companyId = :companyId) " +
            "AND (:category IS NULL OR f.category = :category) " +
            "AND (:status IS NULL OR i.status = :status) " +
            "AND (:fromDate IS NULL OR i.dateExport >= :fromDate) " +
            "AND (:toDate IS NULL OR i.dateExport <= :toDate)")
    Page<InvoiceEntity> searchReportInvoices(
            @Param("companyId") Long companyId,
            @Param("category") Integer category,
            @Param("status") Short status,
            @Param("fromDate") java.time.LocalDate fromDate,
            @Param("toDate") java.time.LocalDate toDate,
            Pageable pageable
    );

    @Query("SELECT i FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id WHERE (:companyId IS NULL OR i.companyId = :companyId) AND f.category = :category AND (:stockIssueType IS NULL OR i.stockIssueType = :stockIssueType) AND (:status IS NULL OR i.status = :status) AND (:fromDate IS NULL OR i.dateExport >= :fromDate) AND (:toDate IS NULL OR i.dateExport <= :toDate)")
    Page<InvoiceEntity> searchReportInvoicesByStockIssueType(@Param("companyId") Long companyId, @Param("category") Integer category, @Param("stockIssueType") Integer stockIssueType, @Param("status") Short status, @Param("fromDate") java.time.LocalDate fromDate, @Param("toDate") java.time.LocalDate toDate, Pageable pageable);

    interface InvoiceReportSummary {
        Long getInvoiceCount();
        Double getTotalBeforeTax();
        Double getTotalVat();
        Double getTotalAmount();
    }

    @Query("SELECT COUNT(i) AS invoiceCount, " +
            "COALESCE(SUM(i.total), 0.0) AS totalBeforeTax, " +
            "COALESCE(SUM(i.vatAmount), 0.0) AS totalVat, " +
            "COALESCE(SUM(i.amount), 0.0) AS totalAmount " +
            "FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id " +
            "WHERE (:companyId IS NULL OR i.companyId = :companyId) " +
            "AND (:category IS NULL OR f.category = :category) " +
            "AND (:status IS NULL OR i.status = :status) " +
            "AND (:fromDate IS NULL OR i.dateExport >= :fromDate) " +
            "AND (:toDate IS NULL OR i.dateExport <= :toDate)")
    InvoiceReportSummary summarizeReportInvoices(
            @Param("companyId") Long companyId,
            @Param("category") Integer category,
            @Param("status") Short status,
            @Param("fromDate") java.time.LocalDate fromDate,
            @Param("toDate") java.time.LocalDate toDate
    );

    @Query("SELECT COUNT(i) AS invoiceCount, COALESCE(SUM(i.total), 0.0) AS totalBeforeTax, COALESCE(SUM(i.vatAmount), 0.0) AS totalVat, COALESCE(SUM(i.amount), 0.0) AS totalAmount FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id WHERE (:companyId IS NULL OR i.companyId = :companyId) AND f.category = :category AND (:stockIssueType IS NULL OR i.stockIssueType = :stockIssueType) AND (:status IS NULL OR i.status = :status) AND (:fromDate IS NULL OR i.dateExport >= :fromDate) AND (:toDate IS NULL OR i.dateExport <= :toDate)")
    InvoiceReportSummary summarizeReportInvoicesByStockIssueType(@Param("companyId") Long companyId, @Param("category") Integer category, @Param("stockIssueType") Integer stockIssueType, @Param("status") Short status, @Param("fromDate") java.time.LocalDate fromDate, @Param("toDate") java.time.LocalDate toDate);

    @Query("SELECT COUNT(i) FROM InvoiceEntity i WHERE i.companyId = :companyId " +
            "AND i.status IN :statuses " +
            "AND i.dateExport BETWEEN :startDate AND :endDate")
    Long countByCompanyIdAndStatusInAndDateExportBetween(
            @Param("companyId") Long companyId,
            @Param("statuses") java.util.List<Short> statuses,
            @Param("startDate") java.time.LocalDate startDate,
            @Param("endDate") java.time.LocalDate endDate
    );

    @Query("SELECT COALESCE(SUM(i.amount), 0.0) FROM InvoiceEntity i WHERE i.companyId = :companyId " +
            "AND i.status IN :statuses " +
            "AND i.dateExport BETWEEN :startDate AND :endDate")
    Double sumAmountByCompanyIdAndStatusInAndDateExportBetween(
            @Param("companyId") Long companyId,
            @Param("statuses") java.util.List<Short> statuses,
            @Param("startDate") java.time.LocalDate startDate,
            @Param("endDate") java.time.LocalDate endDate
    );

    @Query("SELECT COUNT(i) FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id " +
            "WHERE i.companyId = :companyId AND f.category = 2 AND i.status IN :statuses " +
            "AND i.dateExport BETWEEN :startDate AND :endDate")
    Long countSalesByCompanyIdAndStatusInAndDateExportBetween(
            @Param("companyId") Long companyId,
            @Param("statuses") java.util.List<Short> statuses,
            @Param("startDate") java.time.LocalDate startDate,
            @Param("endDate") java.time.LocalDate endDate
    );

    @Query("SELECT COALESCE(SUM(i.amount), 0.0) FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id " +
            "WHERE i.companyId = :companyId AND f.category = 2 AND i.status IN :statuses " +
            "AND i.dateExport BETWEEN :startDate AND :endDate")
    Double sumSalesAmountByCompanyIdAndStatusInAndDateExportBetween(
            @Param("companyId") Long companyId,
            @Param("statuses") java.util.List<Short> statuses,
            @Param("startDate") java.time.LocalDate startDate,
            @Param("endDate") java.time.LocalDate endDate
    );

    interface InvoiceStatusCount {
        Integer getCompanyId();
        Integer getCategory();
        Short getStatus();
        Long getTotal();
    }

    @Query("SELECT i.companyId AS companyId, f.category AS category, i.status AS status, COUNT(i) AS total " +
            "FROM InvoiceEntity i JOIN FormInvoiceEntity f ON i.formId = f.id " +
            "WHERE i.status IN :statuses " +
            "AND i.dateExport = :reportDate " +
            "GROUP BY i.companyId, f.category, i.status")
    List<InvoiceStatusCount> countStatusByDateExport(
            @Param("statuses") List<Short> statuses,
            @Param("reportDate") java.time.LocalDate reportDate
    );
}
