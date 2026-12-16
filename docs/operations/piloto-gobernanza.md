# Piloto local de gobernanza multiagente

El responsable humano de autorizar una ampliación es el usuario. Para la ejecución inicial aprobó un ciclo local de gobernanza, el 100 % de los casos obligatorios correctos, cero falsos bloqueos en los casos válidos y un máximo de 120 segundos por ejecución automatizada. Se registra la duración y se distingue la ejecución de los ensayos previos y de los cambios necesarios después de registrar evidencia.

## Límites

- Rama local `codex/piloto-gobernanza-sin-despliegue`, sin upstream ni publicación durante el piloto. El ejecutor rechaza cualquier otra rama, un upstream o un árbol modificado. No invoca GitHub Actions, despliegues, servicios externos ni herramientas de escritura desatendida.
- La CI del piloto se limita a contenido de solo lectura, sin secretos, entorno de producción, publicación ni credenciales Git persistentes. Se conserva como comprobación informativa. Antes de un piloto remoto debe confirmarse, con autorización, que la política del entorno de producción excluye la rama y que la CI no se ha configurado como obligatoria.
- El lanzador solo admite consultas limitadas al texto explícitamente autorizado. Tanto la escritura como la reanudación desatendida quedan fuera de su interfaz. Las consultas y las respuestas permanecen en `.gradle/agent-consultations`. El relevo manual se registra y requiere autorización humana con los controles intactos.
- Los dos revisores ratificaron el diseño a partir de un resumen autorizado. Su revisión técnica del commit requiere acceso de solo lectura autorizado al contenido y una identidad de revisión acreditada. No se convierte el acuerdo de diseño en aprobación de implementación.

## Ejecución y evidencia

Con Node 24, Git y PowerShell 7, revisar primero el estado y alcance. El commit de implementación lleva `Task: gov-2026-09-17` y su `Agent:` real. El registro mantiene `IMPLEMENTADA` hasta incorporar la evidencia.

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --authorship
node scripts/agents/governance/pilot.mjs
```

El segundo comando ejecuta los casos obligatorios, verifica que el árbol sigue limpio y guarda el resultado con el commit y duración en `docs/operations/validation/gov-2026-09-17.json`. El resultado debe tener salida 0, sin fallos, omisiones, cancelaciones ni casos pendientes. Una persona revisa el resultado. En un commit de coordinación posterior, registrar el commit probado y el SHA-256 del JSON en el ledger. El validador histórico lee la evidencia versionada, verifica el hash y rechaza evidencia caducada si cambian rutas de la tarea.

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --authorship
```

La validación con evidencia permite `VALIDADA` y deja pendientes las revisiones. El perfil del piloto admite únicamente tareas de gobernanza en sus rutas definidas. Incorporar evidencias de la aplicación requiere perfiles específicos y una ampliación autorizada. Un informe completado lleva las líneas `Commit: <sha>` y `Veredicto: <valor>` en `docs/operations/validation/<tarea>/<agente>.md`, con identificador `claude-code`, `codex` o `antigravity`. El validador exige una firma Git confiable y un vínculo único entre agente y huella registrado por el responsable en la configuración local de Git, clave multivaluada `recetas.governance.reviewer` con valor `<Agente>|<huella>`. Sin esa configuración la aprobación falla cerrado. Un trailer por sí solo sirve de trazabilidad y no acredita identidad. Los firmantes y las reglas remotas quedan pendientes de la fase de ampliación.

La suite comprueba estados o campos duplicados, evidencia ausente, alterada u obsoleta, autorrevisión, firma ausente, atribución por tarea, rutas ajenas, bloqueo del modo de escritura y aislamiento del piloto. Los controles HTTP de la aplicación quedan fuera de alcance. Ningún proyecto externo es necesario para ejecutar estos comandos.
