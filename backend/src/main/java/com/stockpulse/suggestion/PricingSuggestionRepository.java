package com.stockpulse.suggestion;

import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.common.TriggerReason;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PricingSuggestionRepository extends JpaRepository<PricingSuggestion, Long> {

    boolean existsByProduct_IdAndStatus(String productId, SuggestionStatus status);

    boolean existsByProduct_IdAndTriggerReasonAndStatus(String productId, TriggerReason trigger, SuggestionStatus status);

    List<PricingSuggestion> findByProduct_IdAndStatus(String productId, SuggestionStatus status);

    List<PricingSuggestion> findByProduct_IdAndTriggerReasonAndStatus(String productId, TriggerReason trigger,
                                                                   SuggestionStatus status);

    @Query("select s from PricingSuggestion s join fetch s.product where s.id = :id")
    Optional<PricingSuggestion> findWithProductById(@Param("id") Long id);

    @Query("select s from PricingSuggestion s join fetch s.product where s.status = :status order by s.createdAt desc")
    List<PricingSuggestion> findByStatusWithProduct(@Param("status") SuggestionStatus status);

    @Query("select s from PricingSuggestion s join fetch s.product order by s.createdAt desc limit 200")
    List<PricingSuggestion> findRecentWithProduct();

    @Query("select s from PricingSuggestion s join fetch s.product where s.product.id = :productId order by s.createdAt desc")
    List<PricingSuggestion> findByProductWithProduct(@Param("productId") String productId);
}
