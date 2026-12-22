package org.gipsybuho.recetasfamiliares.favorites;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FavoriteRecipeRepository extends JpaRepository<FavoriteRecipeEntity, String> {

    Page<FavoriteRecipeEntity> findByFamily_IdAndDeletedFalse(String familyId, Pageable pageable);

    Optional<FavoriteRecipeEntity> findByIdAndFamily_IdAndDeletedFalse(String id, String familyId);

    Optional<FavoriteRecipeEntity> findByIdAndFamily_Id(String id, String familyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<FavoriteRecipeEntity> findLockedByFamily_IdAndRecipe_Id(String familyId, String recipeId);

    /**
     * Lee la fila viva bloqueándola hasta el final de la transacción. Toda escritura REST entra por aquí:
     * así espera a que otra confirme y no guarda encima datos leídos antes, ni devuelve lo recién borrado.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<FavoriteRecipeEntity> findLockedByIdAndFamily_IdAndDeletedFalse(String id, String familyId);

    /** Bloquea lo que va a escribir un push, siempre en el mismo orden para que dos no se esperen entre sí. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<FavoriteRecipeEntity> findLockedByFamily_IdAndIdInOrderById(String familyId, Collection<String> ids);

    List<FavoriteRecipeEntity> findByFamily_IdAndUpdatedAtAfterOrderByUpdatedAtAsc(String familyId, Instant since);

    List<FavoriteRecipeEntity> findByFamily_IdAndUpdatedAtAfter(String familyId, Instant since, Pageable pageable);

    @Query("SELECT MAX(f.updatedAt) FROM FavoriteRecipeEntity f WHERE f.family.id = :familyId")
    Instant findLastActivityAt(@Param("familyId") String familyId);
}
