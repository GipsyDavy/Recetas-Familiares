# Relevo operativo

**Tarea activa:** `gov-2026-12-16`

> **[Agente: Claude Code | Modelo: claude-opus-5-5 | Esfuerzo: DESCONOCIDO | Nivel: H]** · 2026-12-16

## Retomar aquí

Rama local `gov/adaptacion-recetas` en el checkout principal, sin upstream. Empezar por [AGENTS.md §1](AGENTS.md).

- **Hecho:**
  - `gov-2026-09-17` cerrada como `SUSTITUIDA`.
  - `gov-2026-12-16` adapta el sistema a Recetas.
  - Ronda 1 de Codex y de Antigravity: `CAMBIOS_REQUERIDOS`. Los informes están en
    `docs/operations/validation/gov-2026-12-16/`.
  - Ronda 3 de correcciones (hallazgos de Antigravity):
    - merges de PR limpios;
    - perfiles de evidencia de producto;
    - techo de aprobación;
    - independencia de la cadena de sustituciones (`inherited_review`);
    - cola por suplente;
    - superficies H ampliadas;
    - documentos corregidos.
  - Dos hallazgos del plugin de seguridad sobre la ronda 3, corregidos: el registro se repasa entero en orden
    topológico (un merge no oculta versiones intermedias) y un cambio posterior en las rutas de una tarea `APROBADA`
    exige la evidencia vigente de la tarea que lo hace.
  - Pruebas de gobernanza: 42 de 42; 17 mutaciones de los controles nuevos salen en rojo.
  - Implementación en `4ce69e8`; evidencia vigente en el ledger (`VALIDADA`, `blockers_open: 7` hasta que los
    revisores confirmen).
- **Ronda 2 de revisiones (sobre `4ce69e8`):** Codex y Antigravity, `CAMBIOS_REQUERIDOS`. Antigravity da por resueltos
  sus 9 hallazgos de la ronda 1; Codex, 6 de 7. Diez bloqueantes abiertos (`blockers_open: 10`):
  - comprobación previa al merge (`--gate`) que exija `APROBADA` y evidencia vigente antes de integrar en `main`;
    hacerla obligatoria en el ruleset lo decide el usuario;
  - la configuración de servidor de los clientes (`ServerConfig`, `ServerUrlStore`, `ServerUrlPreference`) no es H;
  - una tarea H no puede validarse sin suite: iOS y rutas semánticas H, y rutas H heredadas por una sucesora;
  - el registro no puede rebajar una H a M ni borrar una revisión ya registrada;
  - la evidencia caduca si cambian los insumos de su perfil (`pom.xml`, Gradle);
  - las rondas van con la plaza, no con el titular, y la escalada tras la ronda 3 se admite;
  - `merge-tree` sin escribir en el almacén de Git del repositorio;
  - un cambio posterior a una `APROBADA` hecho por una tarea luego `SUSTITUIDA` se resuelve por su sucesora;
  - una M sin revisión no se puede registrar sin quedar bloqueada (`Task: M` o equivalente).
- **Ronda 4 de correcciones:** los diez bloqueantes corregidos en `5ef42ca`; 50 pruebas y 29 mutaciones en rojo.
  Evidencia vigente en el ledger (`VALIDADA`).
- **Ronda 3 de revisiones (última):** Google Antigravity `APROBADA_CON_RESERVAS` (una Media, dos Bajas); Codex
  `CAMBIOS_REQUERIDOS` con dos Alta: el clasificador por ruta no marca como H `RecipeService.java`, `ApiClient` y
  `AuthRepository` (verificado), y la evidencia no liga `base_commit` ni `owned_paths`. Plaza de Codex escalada.
- **Pendiente: decisión del usuario.** El validador no permite hoy registrar «riesgo aceptado»: una plaza escalada no
  llega a `APROBADA` y `--gate` sigue en rojo. Opción prevista por las reglas: tarea H sucesora con las correcciones y
  revisiones nuevas.
- **Seguridad de la conexión:** el informe y las acciones pendientes del usuario están fuera de Git, en
  `.security-reports/`.

## Avisos

- La rama `archivo/gov-antigravity-2026-09-17` es histórica: no ejecutar sus scripts (su lanzador omite permisos).
- `main` no contiene esta gobernanza. Integrarla requiere la orden del usuario, por PR con merge commit.
- `mvn` no está en el `PATH` de este PC: los perfiles de backend y Desktop fallan hasta instalarlo.
