package vn.hoadon.services;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.hoadon.entity.VatRatesEntity;

import java.util.List;

public interface VatRatesService {

    VatRatesEntity create(VatRatesEntity taxRate);

    List<VatRatesEntity> findAll();
    
    List<VatRatesEntity> findAllOrderedByPrioritize();

    VatRatesEntity findById(Integer id);

    // Cập nhật
    VatRatesEntity update(Integer id, VatRatesEntity taxRate);

    void delete(Integer id);

    Page<VatRatesEntity> pageByUser(Integer userId, Integer status, Pageable pageable, String keyword);

    Page<VatRatesEntity> pageAll(Integer status, Pageable pageable, String keyword);

    void reorder(List<Integer> orderedIds);
}
