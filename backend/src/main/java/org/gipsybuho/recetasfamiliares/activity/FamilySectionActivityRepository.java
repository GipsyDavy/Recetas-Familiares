package org.gipsybuho.recetasfamiliares.activity;

import java.time.Instant;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FamilySectionActivityRepository
        extends JpaRepository<FamilySectionActivityEntity, FamilySectionActivityEntity.Key> {

    Optional<FamilySectionActivityEntity> findByFamilyIdAndSection(String familyId, FamilySection section);

    /** Crea la fila si falta. Si otra transacción la está creando, espera a que termine en vez de chocar con ella. */
    @Modifying
    @Query(value = """
            INSERT INTO family_section_activity (family_id, section, last_activity_at)
            VALUES (:familyId, :section, :lastActivityAt)
            ON CONFLICT (family_id, section) DO NOTHING
            """, nativeQuery = true)
    void createIfMissing(
            @Param("familyId") String familyId,
            @Param("section") String section,
            @Param("lastActivityAt") Instant lastActivityAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<FamilySectionActivityEntity> findLockedByFamilyIdAndSection(String familyId, FamilySection section);
}
