package org.gipsybuho.recetasfamiliares.recipes;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecipeRepository extends JpaRepository<RecipeEntity, String> {

    @EntityGraph(attributePaths = "createdByUser")
    Page<RecipeEntity> findByFamily_IdAndDeletedFalse(String familyId, Pageable pageable);

    @EntityGraph(attributePaths = "createdByUser")
    Optional<RecipeEntity> findByIdAndFamily_IdAndDeletedFalse(String id, String familyId);

    @EntityGraph(attributePaths = "createdByUser")
    Optional<RecipeEntity> findByIdAndFamily_Id(String id, String familyId);

    /**
     * Lee la fila viva bloqueándola hasta el final de la transacción. Toda escritura REST entra por aquí:
     * así espera a que otra confirme y no guarda encima datos leídos antes, ni devuelve lo recién borrado.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RecipeEntity> findLockedByIdAndFamily_IdAndDeletedFalse(String id, String familyId);

    /** Bloquea lo que va a escribir un push, siempre en el mismo orden para que dos no se esperen entre sí. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<RecipeEntity> findLockedByFamily_IdAndIdInOrderById(String familyId, Collection<String> ids);

    List<RecipeEntity> findByFamily_IdAndUpdatedAtAfterOrderByUpdatedAtAsc(String familyId, Instant since);

    @EntityGraph(attributePaths = "createdByUser")
    List<RecipeEntity> findByFamily_IdAndUpdatedAtAfter(String familyId, Instant since, Pageable pageable);

    long countByFamily_IdAndDeletedFalse(String familyId);

    @Query("""
            SELECT r.createdByUser.id AS userId, COUNT(r.id) AS recipeCount
            FROM RecipeEntity r
            WHERE r.family.id = :familyId
              AND r.deleted = false
              AND r.createdByUser IS NOT NULL
            GROUP BY r.createdByUser.id
            """)
    List<CreatorRecipeCount> countActiveRecipesByCreator(@Param("familyId") String familyId);

    @Query("SELECT MAX(r.updatedAt) FROM RecipeEntity r WHERE r.family.id = :familyId")
    Instant findLastActivityAt(@Param("familyId") String familyId);

    interface CreatorRecipeCount {
        String getUserId();
        long getRecipeCount();
    }
}
