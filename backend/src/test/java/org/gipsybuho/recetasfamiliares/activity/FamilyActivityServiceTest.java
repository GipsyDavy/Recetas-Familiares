package org.gipsybuho.recetasfamiliares.activity;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class FamilyActivityServiceTest {

    private static final String FAMILY_ID = "fam-1";
    private static final String ACTOR_ID = "user-actor";
    private static final String OTHER_USER_ID = "user-other";

    private FamilySectionActivityRepository activityRepository;
    private UserSectionLastSeenRepository lastSeenRepository;
    private FamilyActivityRealtimePublisher realtimePublisher;
    private FamilyActivityService service;

    @BeforeEach
    void setUp() {
        activityRepository = Mockito.mock(FamilySectionActivityRepository.class);
        lastSeenRepository = Mockito.mock(UserSectionLastSeenRepository.class);
        realtimePublisher = Mockito.mock(FamilyActivityRealtimePublisher.class);
        service = new FamilyActivityService(activityRepository, lastSeenRepository, realtimePublisher);
    }

    /** Lo subido en segundo plano no significa que quien lo sube haya mirado lo que hicieron los demás. */
    @Test
    void recordActivityKeepsWhatTheActorHadNotSeen() {
        FamilySectionActivityEntity activity = activityAt(Instant.EPOCH.plusSeconds(2));
        when(lastSeenRepository.findByUserIdAndFamilyIdAndSection(ACTOR_ID, FAMILY_ID, FamilySection.RECIPE))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new UserSectionLastSeenEntity(
                        ACTOR_ID, FAMILY_ID, FamilySection.RECIPE, Instant.EPOCH.plusSeconds(1))));

        service.recordActivity(FAMILY_ID, FamilySection.RECIPE, ACTOR_ID); // nunca había mirado
        activity.touch(Instant.EPOCH.plusSeconds(2));
        service.recordActivity(FAMILY_ID, FamilySection.RECIPE, ACTOR_ID); // había mirado antes de lo último

        verify(lastSeenRepository, never()).markSeen(any(), any(), any(), any());
        assertTrue(activity.getLastActivityAt().isAfter(Instant.EPOCH.plusSeconds(2)));
    }

    @Test
    void recordActivityMarksTheActorWhoWasUpToDateAsSeen() {
        Instant before = Instant.EPOCH.plusSeconds(1);
        FamilySectionActivityEntity activity = activityAt(before);
        when(lastSeenRepository.findByUserIdAndFamilyIdAndSection(ACTOR_ID, FAMILY_ID, FamilySection.RECIPE))
                .thenReturn(Optional.of(new UserSectionLastSeenEntity(ACTOR_ID, FAMILY_ID, FamilySection.RECIPE, before)));

        service.recordActivity(FAMILY_ID, FamilySection.RECIPE, ACTOR_ID);

        assertTrue(activity.getLastActivityAt().isAfter(before));
        verify(lastSeenRepository).markSeen(ACTOR_ID, FAMILY_ID, "RECIPE", activity.getLastActivityAt());
    }

    /** Si el reloj del servidor retrocede, quien ya miró se quedaría sin el aviso de lo nuevo. */
    @Test
    void recordActivityAlwaysMovesForward() {
        Instant later = Instant.now().plusSeconds(3600).truncatedTo(ChronoUnit.MICROS);
        FamilySectionActivityEntity activity = activityAt(later);
        when(lastSeenRepository.findByUserIdAndFamilyIdAndSection(any(), any(), any())).thenReturn(Optional.empty());

        service.recordActivity(FAMILY_ID, FamilySection.RECIPE, ACTOR_ID);

        assertEquals(later.plus(1, ChronoUnit.MICROS), activity.getLastActivityAt());
    }

    private FamilySectionActivityEntity activityAt(Instant when) {
        FamilySectionActivityEntity activity = new FamilySectionActivityEntity(FAMILY_ID, FamilySection.RECIPE, when);
        when(activityRepository.findLockedByFamilyIdAndSection(FAMILY_ID, FamilySection.RECIPE)).thenReturn(Optional.of(activity));
        return activity;
    }

    /** Lo subido ya está guardado: si falla el aviso en vivo, quien lo subió tiene que recibir igualmente su respuesta. */
    @Test
    void aFailedLiveNoticeDoesNotReachTheCaller() {
        doThrow(new IllegalStateException("sin canal")).when(realtimePublisher).publish(any(), any(), any());
        activityAt(Instant.EPOCH);
        when(activityRepository.findLockedByFamilyIdAndSection(FAMILY_ID, FamilySection.STOCK))
                .thenReturn(Optional.of(new FamilySectionActivityEntity(FAMILY_ID, FamilySection.STOCK, Instant.EPOCH)));
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.recordActivity(FAMILY_ID, FamilySection.RECIPE, ACTOR_ID);
            service.recordActivity(FAMILY_ID, FamilySection.STOCK, ACTOR_ID);

            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(synchronization -> assertDoesNotThrow(synchronization::afterCommit));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verify(realtimePublisher).publish(FAMILY_ID, FamilySection.RECIPE, ACTOR_ID);
        verify(realtimePublisher).publish(FAMILY_ID, FamilySection.STOCK, ACTOR_ID);
    }

    @Test
    void unseenSectionsReturnsTrueWhenNeverSeenButActivityExists() {
        when(activityRepository.findByFamilyIdAndSection(FAMILY_ID, FamilySection.RECIPE))
                .thenReturn(Optional.of(new FamilySectionActivityEntity(FAMILY_ID, FamilySection.RECIPE, Instant.now())));
        when(activityRepository.findByFamilyIdAndSection(FAMILY_ID, FamilySection.NOTE))
                .thenReturn(Optional.empty());
        when(activityRepository.findByFamilyIdAndSection(FAMILY_ID, FamilySection.STOCK))
                .thenReturn(Optional.empty());
        when(lastSeenRepository.findByUserIdAndFamilyIdAndSection(OTHER_USER_ID, FAMILY_ID, FamilySection.RECIPE))
                .thenReturn(Optional.empty());

        Map<FamilySection, Boolean> result = service.unseenSections(FAMILY_ID, OTHER_USER_ID);

        assertTrue(result.get(FamilySection.RECIPE));
        assertFalse(result.get(FamilySection.NOTE));
        assertFalse(result.get(FamilySection.STOCK));
    }

    @Test
    void unseenSectionsReturnsFalseWhenLastSeenIsAfterLastActivity() {
        Instant activityTime = Instant.now().minusSeconds(60);
        Instant seenTime = Instant.now();
        when(activityRepository.findByFamilyIdAndSection(FAMILY_ID, FamilySection.RECIPE))
                .thenReturn(Optional.of(new FamilySectionActivityEntity(FAMILY_ID, FamilySection.RECIPE, activityTime)));
        when(activityRepository.findByFamilyIdAndSection(FAMILY_ID, FamilySection.NOTE)).thenReturn(Optional.empty());
        when(activityRepository.findByFamilyIdAndSection(FAMILY_ID, FamilySection.STOCK)).thenReturn(Optional.empty());
        when(lastSeenRepository.findByUserIdAndFamilyIdAndSection(OTHER_USER_ID, FAMILY_ID, FamilySection.RECIPE))
                .thenReturn(Optional.of(new UserSectionLastSeenEntity(OTHER_USER_ID, FAMILY_ID, FamilySection.RECIPE, seenTime)));

        Map<FamilySection, Boolean> result = service.unseenSections(FAMILY_ID, OTHER_USER_ID);

        assertFalse(result.get(FamilySection.RECIPE));
    }
}
