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

Un informe completado incluye exactamente una línea canónica de cada tipo, `Commit: <sha>`, `Evidencia-SHA256: <sha256>` y `Veredicto: <valor>`, en `docs/operations/validation/<tarea>/<agente>.md`. Cambiar la sangría, la capitalización o los espacios ante los dos puntos no evita que se detecte un duplicado. Los identificadores admitidos son `claude-code`, `codex` y `antigravity`. El responsable entrega al verificador de confianza un `allowedSigners` como archivo regular, sin enlaces y fuera del directorio Git y de todos los worktrees registrados. El responsable verifica la procedencia de las claves y custodia el archivo con permisos que impidan su modificación por los implementadores. Cada entrada contiene un principal, el literal `ssh-ed25519` y su clave pública. Los principales y las claves del implementador, de los revisores y del `responsable` deben ser distintos.

```powershell
node scripts/agents/governance/validate-review-ledger.mjs --authorship --trust-file RUTA_ABSOLUTA_AUTORIZADA
```

El verificador estricto compara la firma SSH del commit que introdujo el informe vigente con el principal autorizado y el trailer. Cada commit de implementación firmado debe estar acreditado por la clave del implementador. Para los commits sin firma, el responsable comprueba su autoría por un canal independiente y registra `docs/operations/validation/<tarea>/autoria-sin-firma.txt`. Debe firmar con su clave SSH un commit dedicado a ese único archivo con `Agent: Responsable` y `Task: <tarea>`. La constancia usa este formato exacto, con todos los SHA sin firma ordenados alfabéticamente y un salto de línea final.

```text
Task: <id>
Implementador: <nombre que figura en el registro>
Base: <base_commit>
Validado: <validated_commit>
Commit sin firma: <sha completo>
```

La constancia acredita la autoría declarada ante el responsable y mantiene separados a los revisores. Una firma presente pero inválida o no acreditada impide la revisión y queda fuera de esta vía. Sin ancla confiable o sin constancia válida cuando corresponda, el verificador no acredita revisiones. La custodia del ancla y el entorno de ejecución dependen del responsable. `APROBADA` expresa el estado de revisión. La autorización para integrar es una decisión humana separada. El piloto no aprovisiona firmantes ni configura reglas remotas.

La suite comprueba estados o campos duplicados, evidencia ausente, alterada u obsoleta, autorrevisión, firma ausente, atribución por tarea, rutas ajenas, bloqueo del modo de escritura y aislamiento del piloto. Los controles HTTP de la aplicación quedan fuera de alcance. Ningún proyecto externo es necesario para ejecutar estos comandos.
