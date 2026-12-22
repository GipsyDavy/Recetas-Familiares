package org.gipsybuho.recetasfamiliares.families;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FamilyRepository extends JpaRepository<FamilyEntity, String> {

    /**
     * Lee la familia bloqueando su fila hasta el final de la transacción: ordena los push de una misma
     * familia. No detiene a quien solo inserta filas que apuntan a ella.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<FamilyEntity> findLockedById(String id);

    /** Familias cuyo avatar apunta al archivo local dado (URL absoluta o relativa). */
    @Query("""
            SELECT f.id
            FROM FamilyEntity f
            WHERE f.deleted = false
              AND (f.avatarUrl = :absoluteUrl OR f.avatarUrl = :relativePath)
            """)
    List<String> findIdsByAvatarLocalUrl(
            @Param("absoluteUrl") String absoluteUrl,
            @Param("relativePath") String relativePath
    );
}
