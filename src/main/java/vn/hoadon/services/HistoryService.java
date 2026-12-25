package vn.hoadon.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.hoadon.dto.history.HistoryDto;

import java.util.List;

public interface HistoryService {
    HistoryDto save(HistoryDto dto);

    List<HistoryDto> listByRegisterInvoice(Long companyId, Long registerInvoiceId);

    List<HistoryDto> listByInvoice(Long companyId, Long invoiceId);

    List<HistoryDto> listRecentByCompany(Long companyId, int limit);

    Page<HistoryDto> pageNotificationsByCompany(Long companyId, int showNotify, int status, Pageable pageable);

    long countUnreadNotifications(Long companyId, Long userId, int showNotify, int status);
}
