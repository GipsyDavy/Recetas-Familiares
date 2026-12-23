package org.gipsybuho.recetasfamiliares.activity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Unico punto de escritura de actividad de familia (avisos de recetas/notas/
 * stock, item 20 del roadmap). "No visto" se calcula comparando timestamps,
 * sin contar eventos individuales -- mismo criterio que el fix aplicado hoy
 * en PrivateInboxPing (contar eventos permite sobre-contar en ediciones).
 */
@Service
public class FamilyActivityService {

    private static final Logger log = LoggerFactory.getLogger(FamilyActivityService.class);

    private final FamilySectionActivityRepository activityRepository;
    private final UserSectionLastSeenRepository lastSeenRepository;
    private final FamilyActivityRealtimePublisher realtimePublisher;

    public FamilyActivityService(
            FamilySectionActivityRepository activityRepository,
            UserSectionLastSeenRepository lastSeenRepository,
            FamilyActivityRealtimePublisher realtimePublisher
    ) {
        this.activityRepository = activityRepository;
        this.lastSeenRepository = lastSeenRepository;
        this.realtimePublisher = realtimePublisher;
    }

    @Transactional
    public void recordActivity(String familyId, FamilySection section, String actorUserId) {
        // Con la fila bloqueada y la hora tomada después, dos cambios a la vez se anotan uno tras otro y el segundo ve el primero
        activityRepository.createIfMissing(familyId, section.name(), Instant.EPOCH);
        FamilySectionActivityEntity activity = activityRepository
                .findLockedByFamilyIdAndSection(familyId, section)
                .orElseThrow();
        // Siempre después de lo anterior, con la precisión de la base: ni un salto del reloj oculta un cambio
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (!now.isAfter(activity.getLastActivityAt())) {
            now = activity.getLastActivityAt().plus(1, ChronoUnit.MICROS);
        }
        // Si le quedaba algo de otros por ver, lo que sube (quizá en segundo plano) no lo da por visto
        if (!activity.getLastActivityAt().isAfter(lastSeenAt(familyId, section, actorUserId))) {
            lastSeenRepository.markSeen(actorUserId, familyId, section.name(), now);
        }
        activity.touch(now);
        activityRepository.save(activity);
        publishAfterCommit(familyId, section, actorUserId);
    }

    /**
     * Envia el ping solo tras confirmar el commit real de la transaccion (misma
     * razon que PrivateChatService.publishAfterCommit): publicar dentro de la
     * transaccion notificaria a un suscriptor antes de que la fila sea visible
     * para otras conexiones, o incluso si la transaccion externa que invoco
     * recordActivity (p.ej. RecipeService.createRecipe) hiciera rollback despues.
     */
    private void publishAfterCommit(String familyId, FamilySection section, String actorUserId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            publish(familyId, section, actorUserId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publish(familyId, section, actorUserId);
            }
        });
    }

    /** El cambio ya está confirmado: si falla el aviso en vivo, el cliente no puede recibir un error por él. */
    private void publish(String familyId, FamilySection section, String actorUserId) {
        try {
            realtimePublisher.publish(familyId, section, actorUserId);
        } catch (RuntimeException exception) {
            log.warn("Family activity notice failed for section={}", section, exception);
        }
    }

    @Transactional
    public void markSeen(String familyId, FamilySection section, String userId) {
        lastSeenRepository.markLatestSeen(userId, familyId, section.name());
    }

    @Transactional(readOnly = true)
    public Map<FamilySection, Boolean> unseenSections(String familyId, String userId) {
        Map<FamilySection, Boolean> result = new EnumMap<>(FamilySection.class);
        for (FamilySection section : FamilySection.values()) {
            result.put(section, isUnseen(familyId, section, userId));
        }
        return result;
    }

    private boolean isUnseen(String familyId, FamilySection section, String userId) {
        return activityRepository.findByFamilyIdAndSection(familyId, section)
                .map(activity -> activity.getLastActivityAt().isAfter(lastSeenAt(familyId, section, userId)))
                .orElse(false);
    }

    private Instant lastSeenAt(String familyId, FamilySection section, String userId) {
        return lastSeenRepository.findByUserIdAndFamilyIdAndSection(userId, familyId, section)
                .map(UserSectionLastSeenEntity::getLastSeenAt)
                .orElse(Instant.EPOCH);
    }
}
