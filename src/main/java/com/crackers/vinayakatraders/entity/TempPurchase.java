package com.crackers.vinayakatraders.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Entity
@Table(name = "temp_purchases")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TempPurchase {
    @Id
    @SequenceGenerator(
            name = "temp_purchases_id_seq",
            sequenceName = "temp_purchases_id_seq",
            allocationSize = 50
    )
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "temp_purchases_id_seq"
    )
    @Column(name = "id", updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "temp_bill_id", nullable = false)
    private TempBill tempBill;

    @Column(name = "mobile")
    private String mobile;

    @Column(name = "mrp_or_net")
    private Integer mrpOrNet;

    @Column(name = "item")
    private String item;

    @Column(name = "quantity")
    private Integer quantity;

    @Column(name = "discount")
    private String discount;

    @Column(name = "sub_total", precision = 12, scale = 2)
    private BigDecimal subTotal;
}
