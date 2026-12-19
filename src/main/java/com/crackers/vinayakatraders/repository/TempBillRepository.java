package com.crackers.vinayakatraders.repository;

import com.crackers.vinayakatraders.dto.CommentsAndFinalizedAmt;
import com.crackers.vinayakatraders.entity.TempBill;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TempBillRepository extends JpaRepository<TempBill, Long> {

    @Query("""
        SELECT new com.crackers.vinayakatraders.dto.CommentsAndFinalizedAmt(
            t.id,
            t.comments,
            t.finalizedAmt
        )
        FROM TempBill t
        ORDER BY t.id
    """)
    List<CommentsAndFinalizedAmt> findAllCommentsAndFinalizedAmounts();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TempBill t WHERE t.id = :id")
    Optional<TempBill> findByIdForUpdate(@Param("id") Long id);

    @Modifying
    @Query("DELETE FROM TempBill t WHERE t.id = :id")
    void deleteTempBillById(@Param("id") Long id);
}
