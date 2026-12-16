# Piloto local de gobernanza multiagente

El responsable humano de autorizar una ampliación es el usuario. Para la ejecución inicial aprobó un ciclo local de gobernanza, el 100 % de los casos obligatorios correctos, cero falsos bloqueos en los casos válidos y un máximo de 120 segundos por ejecución automatizada. Se registra la duración y se distingue la ejecución de los ensayos previos y de los cambios necesarios después de registrar evidencia.

## Límites

- Rama local `codex/piloto-gobernanza-sin-despliegue`, sin upstream ni publicación durante el piloto. El ejecutor verifica rama, upstream y árbol limpio antes y después de la suite. No invoca GitHub Actions, despliegues, servicios externos ni herramientas de escritura desatendida. Estos controles delimitan el ejecutor local. La autorización y la protección del entorno remoto deben resolverse por separado.
- La CI del piloto se limita a contenido de solo lectura, sin secretos, entorno de producción, publicación ni credenciales Git persistentes. El modo `--informative` comprueba historia, evidencia y formato de los informes y declara que las firmas quedaron sin verificar. Antes de un piloto remoto debe confirmarse, con autorización, que la política del entorno de producción excluye la rama y que la CI sigue siendo informativa.
- El lanzador comprueba que los bytes del resumen coinciden con la huella SHA-256 previamente aprobada por una persona. Calcular esa huella por sí solo no concede autorización de envío. Tanto la escritura como la reanudación desatendida quedan fuera de su interfaz. Las consultas y respuestas permanecen en `.gradle/agent-consultations`. El relevo manual se registra y mantiene los controles intactos. `-Risk` aplica el perfil de Claude de la [política de modelos](modelos-multiagente.md).
- Los dos revisores ratificaron el diseño a partir de un resumen autorizado. Su revisión técnica del commit requiere acceso de solo lectura autorizado al contenido y una identidad de revisión acreditada. No se convierte el acuerdo de diseño en aprobación de implementación.

## Ejecución y evidencia

Con Node 24, Git, OpenSSH y PowerShell 7, revisar primero el estado y alcance. En Windows se usa OpenSSH nativo para las firmas. Las pruebas de enlaces requieren permiso local para crear enlaces en un directorio temporal. El commit de implementación lleva `Task: gov-2026-09-17` y su `Agent:` real. El registro mantiene `IMPLEMENTADA` hasta incorporar la evidencia.

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --authorship
node scripts/agents/governance/pilot.mjs
```

El segundo comando ejecuta los casos obligatorios, verifica que el árbol sigue limpio y guarda el resultado con el commit y duración en `docs/operations/validation/gov-2026-09-17.json`. Un nuevo piloto sustituye de forma atómica un archivo anterior regular, y Git conserva la versión previa. El resultado debe tener salida 0, sin fallos, omisiones, cancelaciones ni casos pendientes. Una persona revisa el resultado. El implementador registra el resultado, el commit probado y el SHA-256 del JSON en un commit de coordinación posterior. El coordinador puede actualizar el ledger y el relevo. El validador histórico aplica el hash y caduca la evidencia si cambian rutas de la tarea o insumos que usa la suite, incluido el workflow de producción que se inspecciona.

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --authorship
```

La validación con evidencia permite `VALIDADA` y deja pendientes las revisiones. El perfil del piloto admite únicamente tareas de gobernanza en sus rutas definidas. Incorporar evidencias de la aplicación requiere perfiles específicos y una ampliación autorizada.

Un informe completado incluye exactamente una línea de cada tipo, `Commit: <sha>`, `Evidencia-SHA256: <sha256>` y `Veredicto: <valor>`, en `docs/operations/validation/<tarea>/<agente>.md`. Los identificadores admitidos son `claude-code`, `codex` y `antigravity`. El responsable entrega al verificador de confianza un `allowedSigners` externo a los checkouts y a Git, custodiado con permisos que impidan su modificación por los implementadores. Cada entrada contiene un principal, `ssh-ed25519` y su clave pública, con un principal y una clave distintos por revisor. El responsable verifica el origen de las claves antes de aceptarlas.

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --authorship --trust-file RUTA_ABSOLUTA_AUTORIZADA
```

El verificador estricto compara el firmante SSH del commit que introdujo el informe vigente, el principal autorizado, el trailer y las huellas de los commits de implementación con firma SSH. Sin un ancla confiable no acredita revisiones. La verificación depende de que el invocador y el ancla estén bajo control del responsable. Una ejecución del propio implementador con un ancla de su elección no autoriza el cierre. `APROBADA` expresa el estado de revisión. La autorización para integrar es una decisión humana separada. El piloto no aprovisiona firmantes ni configura reglas remotas.

La suite comprueba estados o campos duplicados, evidencia ausente, alterada u obsoleta, autorrevisión, firma ausente, atribución por tarea, rutas ajenas, bloqueo del modo de escritura y aislamiento del piloto. Los controles HTTP de la aplicación quedan fuera de alcance. Ningún proyecto externo es necesario para ejecutar estos comandos.
