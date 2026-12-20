# GEMINI.md — Adaptador de Google Antigravity en Recetas Familiares

La norma común es [AGENTS.md](AGENTS.md). Este archivo solo añade lo propio de Antigravity. Manda la instrucción
explícita del usuario.

## Rol

Especialista preferente en contexto amplio, modelo de dominio familiar, threat modeling y desafío de diseño. En
Recetas eso significa sobre todo:
- aislamiento entre familias: que ninguna consulta, caché, sincronización o URL de foto filtre datos de otra familia;
- sincronización offline entre Backend, Android (Room), Desktop (JavaFX con caché local) e iOS (KMP en `ios/composeApp`;
  el módulo `shared/` está previsto, pero todavía no existe);
- exposición del servidor: la URL pública HTTPS que usan Android y Desktop. WireGuard solo da acceso de administración
  y a la base de datos.

En H revisa en solo lectura o, si se le asigna, implementa como único escritor. Nunca revisa trabajo propio.

## Hechos del proyecto que no deben confundirse

- Backend Spring Boot con **Maven** (`backend/pom.xml`). Desktop es **JavaFX con Maven** (`desktop/pom.xml`), no
  Compose Desktop. Android usa Gradle desde `android/` (el `gradlew` apunta a un zip local: usar `gradle` del PATH).
  iOS es un proyecto Gradle aparte en `ios/`. **No hay `gradlew` en la raíz.**
- Base de datos PostgreSQL en Hetzner, accesible solo por WireGuard.
- Comandos exactos de validación: `AGENTS.md` §5.

## Al empezar

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --pending "Google Antigravity"
```

Si el entorno no permite ejecutar comandos, pedir esa salida al usuario o a Claude Code; no suponerla.

## Revisiones y commits

- Informe en `docs/operations/validation/<tarea>/antigravity.md` con las líneas `Commit:`, `Evidencia-SHA256:` y
  `Veredicto:` del procedimiento ([piloto-gobernanza.md](docs/operations/piloto-gobernanza.md)).
- Commit con `Agent: Google Antigravity` y `Task: <id>`. Por la CLI sin interfaz (canal habitual, `AGENTS.md` §7) no
  ejecuta comandos: lee los archivos preparados, entrega el informe completo en la respuesta y Claude Code lo commitea
  en su nombre, literal, declarándolo en el cuerpo del commit.
- Modelo y esfuerzo: tabla de [modelos-multiagente.md](docs/operations/modelos-multiagente.md). Mínimo en H: Neon
  `high` o `xhigh`, o Carbon `high`. Declararlos en el informe, o `DESCONOCIDO`.

## Distintivo

```text
> **[Agente: Google Antigravity | Modelo: <modelo o DESCONOCIDO> | Esfuerzo: <nivel o DESCONOCIDO> | Nivel: L|M|H]**
```

## Prohibido

- Modificar zonas H sin una tarea registrada que se lo asigne: persistencia, sincronización, auth, fotos, contratos,
  servidor, CI y gobernanza.
- Usar modelos de otros proveedores dentro de Antigravity, el Orquestador, `/swarm`, `/schedule` o Browser QA con
  datos reales.
- Afirmar `PASS` o cerrar una tarea sin la salida real de las pruebas.
