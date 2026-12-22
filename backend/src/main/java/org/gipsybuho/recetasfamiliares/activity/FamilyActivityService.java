package org.gipsybuho.recetasfamiliares.activity;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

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
        Instant now = Instant.now();
        // Antes de anotar la suya: si le quedaba algo de otros por ver, lo que sube (quizá en segundo plano) no lo da por visto
        boolean actorUpToDate = !isUnseen(familyId, section, actorUserId);
        FamilySectionActivityEntity activity = activityRepository
                .findByFamilyIdAndSection(familyId, section)
                .orElseGet(() -> new FamilySectionActivityEntity(familyId, section, now));
        activity.touch(now);
        activityRepository.save(activity);
        if (actorUpToDate) {
            markSeenAt(familyId, section, actorUserId, now);
        }
        publishAfterCommit(familyId, section);
    }

    /**
     * Envia el ping solo tras confirmar el commit real de la transaccion (misma
     * razon que PrivateChatService.publishAfterCommit): publicar dentro de la
     * transaccion notificaria a un suscriptor antes de que la fila sea visible
     * para otras conexiones, o incluso si la transaccion externa que invoco
     * recordActivity (p.ej. RecipeService.createRecipe) hiciera rollback despues.
     */
    private void publishAfterCommit(String familyId, FamilySection section) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            realtimePublisher.publish(familyId, section);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                realtimePublisher.publish(familyId, section);
            }
        });
    }

    @Transactional
    public void markSeen(String familyId, FamilySection section, String userId) {
        markSeenAt(familyId, section, userId, Instant.now());
    }

    private void markSeenAt(String familyId, FamilySection section, String userId, Instant when) {
        UserSectionLastSeenEntity seen = lastSeenRepository
                .findByUserIdAndFamilyIdAndSection(userId, familyId, section)
                .orElseGet(() -> new UserSectionLastSeenEntity(userId, familyId, section, when));
        seen.touch(when);
        lastSeenRepository.save(seen);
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
        Instant lastActivity = activityRepository.findByFamilyIdAndSection(familyId, section)
                .map(FamilySectionActivityEntity::getLastActivityAt)
                .orElse(null);
        if (lastActivity == null) {
            return false;
        }
        Instant lastSeen = lastSeenRepository.findByUserIdAndFamilyIdAndSection(userId, familyId, section)
                .map(UserSectionLastSeenEntity::getLastSeenAt)
                .orElse(Instant.EPOCH);
        return lastActivity.isAfter(lastSeen);
    }
}
