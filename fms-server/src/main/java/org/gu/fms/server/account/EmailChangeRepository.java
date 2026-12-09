package org.gu.fms.server.account;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailChangeRepository extends JpaRepository<EmailChangeEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from EmailChangeEntity c where c.tokenHash = :tokenHash")
    Optional<EmailChangeEntity> lockByTokenHash(@Param("tokenHash") String tokenHash);

    @Query("select c from EmailChangeEntity c where c.userId = :userId and c.usedAt is null and c.cancelledAt is null")
    List<EmailChangeEntity> findOpen(@Param("userId") long userId);
}
