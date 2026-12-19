package com.crackers.vinayakatraders.repository;

import com.crackers.vinayakatraders.entity.TempPurchase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TempPurchaseRepository extends JpaRepository<TempPurchase, Long> {

    List<TempPurchase> findByTempBillIdOrderByIdAsc(Long tempBillId);

    @Modifying
    @Query("DELETE FROM TempPurchase t WHERE t.tempBill.id = :tempBillId")
    void deleteByTempBillId(@Param("tempBillId") Long tempBillId);
}
