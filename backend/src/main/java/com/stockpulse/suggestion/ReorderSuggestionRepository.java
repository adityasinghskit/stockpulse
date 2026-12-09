package com.stockpulse.suggestion;

import com.stockpulse.common.SuggestionStatus;
import com.stockpulse.common.TriggerReason;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReorderSuggestionRepository extends JpaRepository<ReorderSuggestion, Long> {

    boolean existsByProduct_IdAndStatus(String productId, SuggestionStatus status);

    boolean existsByProduct_IdAndTriggerReasonAndStatus(String productId, TriggerReason trigger, SuggestionStatus status);

    List<ReorderSuggestion> findByProduct_IdAndStatus(String productId, SuggestionStatus status);

    List<ReorderSuggestion> findByProduct_IdAndTriggerReasonAndStatus(String productId, TriggerReason trigger,
                                                                   SuggestionStatus status);

    @Query("select s from ReorderSuggestion s join fetch s.product where s.id = :id")
    Optional<ReorderSuggestion> findWithProductById(@Param("id") Long id);

    @Query("select s from ReorderSuggestion s join fetch s.product where s.status = :status order by s.createdAt desc")
    List<ReorderSuggestion> findByStatusWithProduct(@Param("status") SuggestionStatus status);

    @Query("select s from ReorderSuggestion s join fetch s.product order by s.createdAt desc limit 200")
    List<ReorderSuggestion> findRecentWithProduct();

    @Query("select s from ReorderSuggestion s join fetch s.product where s.product.id = :productId order by s.createdAt desc")
    List<ReorderSuggestion> findByProductWithProduct(@Param("productId") String productId);
}
