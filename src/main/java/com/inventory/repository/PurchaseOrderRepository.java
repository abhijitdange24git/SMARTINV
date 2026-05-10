package com.inventory.repository;

import com.inventory.entity.PurchaseOrder;
import com.inventory.entity.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Collection;
import java.util.Optional;

@Repository
public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {
    List<PurchaseOrder> findAllByOrderByOrderDateDescIdDesc();
    List<PurchaseOrder> findAllBySupplierId(Long supplierId);
    List<PurchaseOrder> findAllBySupplierIdOrderByCreatedAtDesc(Long supplierId);
    List<PurchaseOrder> findAllBySupplierIdAndStatusInOrderByCreatedAtDesc(Long supplierId, Collection<OrderStatus> statuses);
    List<PurchaseOrder> findAllBySupplierIdAndStatusAndActualDeliveryDateIsNotNull(Long supplierId, OrderStatus status);
    Optional<PurchaseOrder> findByIdAndSupplierId(Long id, Long supplierId);
    Optional<PurchaseOrder> findByIdAndSupplierIdAndStatusIn(Long id, Long supplierId, Collection<OrderStatus> statuses);
    boolean existsByItemsProductIdAndStatus(Long productId, OrderStatus status);

    @Query("""
            SELECT DISTINCT po
            FROM PurchaseOrder po
            LEFT JOIN FETCH po.supplier
            LEFT JOIN FETCH po.items item
            LEFT JOIN FETCH item.product
            WHERE po.id = :id
            """)
    Optional<PurchaseOrder> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT DISTINCT po
            FROM PurchaseOrder po
            LEFT JOIN FETCH po.supplier
            LEFT JOIN FETCH po.items item
            LEFT JOIN FETCH item.product
            WHERE po.supplier.id = :supplierId
            ORDER BY po.createdAt DESC, po.id DESC
            """)
    List<PurchaseOrder> findAllWithDetailsBySupplierId(@Param("supplierId") Long supplierId);
}
