package org.gipsybuho.recetasfamiliares.activity;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserSectionLastSeenRepository
        extends JpaRepository<UserSectionLastSeenEntity, UserSectionLastSeenEntity.Key> {

    Optional<UserSectionLastSeenEntity> findByUserIdAndFamilyIdAndSection(
            String userId, String familyId, FamilySection section);

    /** En una sola sentencia y sin retroceder: la misma persona puede marcarla desde dos dispositivos a la vez. */
    @Modifying
    @Query(value = """
            INSERT INTO user_section_last_seen (user_id, family_id, section, last_seen_at)
            VALUES (:userId, :familyId, :section, :lastSeenAt)
            ON CONFLICT (user_id, family_id, section)
            DO UPDATE SET last_seen_at = GREATEST(user_section_last_seen.last_seen_at, EXCLUDED.last_seen_at)
            """, nativeQuery = true)
    void markSeen(
            @Param("userId") String userId,
            @Param("familyId") String familyId,
            @Param("section") String section,
            @Param("lastSeenAt") Instant lastSeenAt);

    /**
     * Da por visto hasta el último cambio ya confirmado, no hasta la hora actual: uno que se esté guardando todavía no se
     * podía ver. Sin actividad no hay nada que marcar.
     */
    @Modifying
    @Query(value = """
            INSERT INTO user_section_last_seen (user_id, family_id, section, last_seen_at)
            SELECT :userId, family_id, section, last_activity_at
            FROM family_section_activity
            WHERE family_id = :familyId AND section = :section
            ON CONFLICT (user_id, family_id, section)
            DO UPDATE SET last_seen_at = GREATEST(user_section_last_seen.last_seen_at, EXCLUDED.last_seen_at)
            """, nativeQuery = true)
    void markLatestSeen(
            @Param("userId") String userId,
            @Param("familyId") String familyId,
            @Param("section") String section);
}
