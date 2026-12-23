package org.gipsybuho.recetasfamiliares.activity;

/** Con quién hizo el cambio, para que su propia aplicación no se lo anuncie como novedad. Las anteriores lo ignoran. */
public record FamilyActivityPing(FamilySection section, String actorUserId) {
}
