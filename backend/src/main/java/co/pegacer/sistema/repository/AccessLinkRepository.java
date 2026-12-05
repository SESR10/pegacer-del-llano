package co.pegacer.sistema.repository;

import co.pegacer.sistema.entity.AccessLink;
import co.pegacer.sistema.entity.AppUser;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AccessLinkRepository extends JpaRepository<AccessLink, Long> {
    Optional<AccessLink> findByTokenHash(String tokenHash);

    /** Bloquea la fila: dos clics al mismo tiempo no pueden usar el mismo enlace dos veces. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from AccessLink l where l.tokenHash = :tokenHash")
    Optional<AccessLink> findForUpdateByTokenHash(@Param("tokenHash") String tokenHash);

    /** Invitaciones sin usar, sin cancelar y vigentes. */
    List<AccessLink> findByPurposeAndUsedAtIsNullAndCancelledAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
            AccessLink.Purpose purpose, Instant now);

    List<AccessLink> findByPurposeAndUserAndUsedAtIsNullAndCancelledAtIsNull(AccessLink.Purpose purpose, AppUser user);
}
