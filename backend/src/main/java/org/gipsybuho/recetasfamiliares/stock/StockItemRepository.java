package org.gipsybuho.recetasfamiliares.stock;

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

public interface StockItemRepository extends JpaRepository<StockItemEntity, String> {

    Page<StockItemEntity> findByFamily_IdAndDeletedFalse(String familyId, Pageable pageable);

    Optional<StockItemEntity> findByIdAndFamily_IdAndDeletedFalse(String id, String familyId);

    Optional<StockItemEntity> findByIdAndFamily_Id(String id, String familyId);

    /**
     * Lee la fila viva bloqueándola hasta el final de la transacción. Toda escritura REST entra por aquí:
     * así espera a que otra confirme y no guarda encima datos leídos antes, ni devuelve lo recién borrado.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StockItemEntity> findLockedByIdAndFamily_IdAndDeletedFalse(String id, String familyId);

    /** Bloquea lo que va a escribir un push, siempre en el mismo orden para que dos no se esperen entre sí. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<StockItemEntity> findLockedByFamily_IdAndIdInOrderById(String familyId, Collection<String> ids);

    List<StockItemEntity> findByFamily_IdAndUpdatedAtAfterOrderByUpdatedAtAsc(String familyId, Instant since);

    List<StockItemEntity> findByFamily_IdAndUpdatedAtAfter(String familyId, Instant since, Pageable pageable);

    long countByFamily_IdAndDeletedFalse(String familyId);

    @Query("SELECT MAX(s.updatedAt) FROM StockItemEntity s WHERE s.family.id = :familyId")
    Instant findLastActivityAt(@Param("familyId") String familyId);
}
