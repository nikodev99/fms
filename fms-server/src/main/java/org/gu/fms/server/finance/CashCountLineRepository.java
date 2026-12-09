package org.gu.fms.server.finance;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Cash counts of closings (the closing id is scoped by organisation by the caller). */
public interface CashCountLineRepository extends JpaRepository<CashCountLineEntity, Long> {

    List<CashCountLineEntity> findByClosingIdInOrderByClosingIdAscIdAsc(Collection<Long> closingIds);

    boolean existsByClosingId(Long closingId);
}
