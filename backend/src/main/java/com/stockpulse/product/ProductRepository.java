package com.stockpulse.product;

import com.stockpulse.common.Category;
import com.stockpulse.common.ProductStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, String> {

    boolean existsBySku(String sku);

    List<Product> findByStatus(ProductStatus status);

    @Query(value = "select nextval('product_id_seq')", nativeQuery = true)
    long nextIdValue();

    /** Average demand velocity of the other products in the category (null when there are none). */
    @Query("select avg(p.demandVelocity) from Product p where p.category = :category and p.id <> :id")
    Double averageVelocityOfPeers(@Param("category") Category category, @Param("id") String id);

    /**
     * Status-only write used by the async loop. Deliberately does not bump @Version, so
     * queuing a suggestion never makes a concurrent order or accept fail.
     */
    @Modifying
    @Query("update Product p set p.status = :status where p.id = :id")
    void updateStatus(@Param("id") String id, @Param("status") ProductStatus status);
}
