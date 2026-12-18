package org.gipsybuho.recetasfamiliares.shopping;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShoppingListRepository extends JpaRepository<ShoppingListEntity, String> {

    Page<ShoppingListEntity> findByFamily_IdAndDeletedFalse(String familyId, Pageable pageable);

    Optional<ShoppingListEntity> findByIdAndFamily_IdAndDeletedFalse(String id, String familyId);

    Optional<ShoppingListEntity> findByIdAndFamily_Id(String id, String familyId);

    /**
     * Lee la lista bloqueando su fila hasta el final de la transacción. Toda escritura de la lista o de sus
     * productos (REST y sincronización) entra por aquí antes de leer nada más, así que dos escrituras sobre
     * la misma lista se ordenan y ninguna guarda encima datos leídos antes de que la otra confirmara.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ShoppingListEntity> findLockedByIdAndFamily_Id(String id, String familyId);

    List<ShoppingListEntity> findByFamily_IdAndUpdatedAtAfterOrderByUpdatedAtAsc(String familyId, Instant since);

    List<ShoppingListEntity> findByFamily_IdAndUpdatedAtAfter(String familyId, Instant since, Pageable pageable);

    @Query("SELECT MAX(l.updatedAt) FROM ShoppingListEntity l WHERE l.family.id = :familyId")
    Instant findLastActivityAt(@Param("familyId") String familyId);
}
