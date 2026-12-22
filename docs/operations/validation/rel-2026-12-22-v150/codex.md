Commit: 0ebd640e56b4d1f3883e48a07bb18a13851c7025
Evidencia-SHA256: 357ae7bbcbab88a96de1eeb796f89e06965b921bcd708fb348c0cbc69c6b66cf
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `rel-2026-12-22-v150` · Ronda 1 de 3 · Revisión independiente en solo lectura.

El host no me permite confirmar el modelo ni el esfuerzo efectivos.

**No encuentro bloqueantes introducidos por este cambio. Las comprobaciones son suficientes para solicitar la firma oficial de Android.** La publicación de Windows debe esperar a que se compruebe el arranque del ejecutable empaquetado y la actualización sobre la 1.4.1.

## 1. Archivos revisados

| Archivo | Resultado |
|---|---|
| `.agents/review-ledger.yaml` | Correcto. Nivel H, base, alcance y revisores coherentes. |
| `HANDOFF.md` | Correcto para el punto de corte del commit. |
| `android/app/build.gradle.kts` | Correcto. Únicamente `5 → 6` y `1.4.2 → 1.5.0`. |
| `desktop/pom.xml` | Correcto. Solo cambia la versión del proyecto. |
| `desktop/dependency-reduced-pom.xml` | Correcto. Solo cambia la versión del proyecto. |
| `desktop/build-installer.ps1` | Correcto. Solo cambia `$AppVersion`. |
| `desktop/installer/nsis-welcome.bmp` | Correcto. Verificado el cambio de los dígitos de versión. |
| `docs/publicar-una-version.md` | Correctas las dos modificaciones. Quedan reservas sobre el procedimiento anterior. |
| `docs/roadmap.md` | Correcto. Reclasificación de M a H justificada. |
| `docs/versiones/v1.5.0.md` | Coherente con la versión. Reserva sobre el nombre del APK. |

El rango contiene cuatro commits. He separado el commit documental M `9d3bfb7` de los tres correspondientes a la tarea H.

## 2. Hallazgos

### R1 — Media. Arranque del ejecutable de Windows sin acreditar

**Archivo:** `desktop/build-installer.ps1:431-440`.

**Origen:** limitación de validación de la entrega actual. La lógica de empaquetado es anterior.

**Escenario:** el instalador se genera correctamente y los archivos empaquetados funcionan con el Java de desarrollo, pero el ejecutable distribuido utiliza su propio lanzador y runtime. Podría instalarse correctamente y después no mostrar ninguna ventana.

La existencia del ejecutable que comprueba el script no acredita su funcionamiento. Tampoco hay evidencia suficiente para atribuir el problema al antivirus.

**Propuesta mínima:** antes de publicar Windows, instalar sobre una 1.4.1 en un entorno de prueba, arrancar desde el acceso directo con el runtime incluido y comprobar ventana, sesión, preferencias y versión.

**Decisión:** condiciona la publicación de Windows. No impide aprobar el cambio de numeración ni solicitar la firma de Android.

### R2 — Media. El procedimiento de publicación de Android presupone una configuración local

**Archivos:** `docs/publicar-una-version.md:43-49`, `android/gradle/wrapper/gradle-wrapper.properties:3`, `android/app/build.gradle.kts:3-12,50-52`.

**Origen:** anterior a esta tarea.

**Escenario:** el procedimiento utiliza `./gradlew assembleRelease`, pero el wrapper apunta a un ZIP local en `C:/tmp/tools/`. Además, el resultado documentado presupone que está configurada la firma.

El artefacto disponible durante esta revisión es `app-release-unsigned.apk`, confirmado también por `output-metadata.json`.

**Propuesta mínima:** documentar el uso de Gradle 9.5.1 disponible en el entorno, como ya establece el proyecto, y distinguir expresamente la compilación sin firmar de la generación del APK oficial. Comprobar la firma antes de distribuir.

**Decisión:** corregible en una tarea documental posterior. La comprobación de la firma resulta necesaria antes de publicar.

### R3 — Baja. Nombre del APK diferente entre las notas y el procedimiento

**Archivos:** `docs/versiones/v1.5.0.md:36` y `docs/publicar-una-version.md:58-60,89`.

**Origen:** discrepancia introducida al añadir las notas nuevas frente al procedimiento existente.

Las notas indican `RecetasFamiliares-v1.5.0.apk`. El procedimiento sube `app-release.apk` sin incluir un paso de renombrado.

**Escenario:** una persona sigue las instrucciones de la página de la versión y no encuentra el fichero indicado.

**Propuesta mínima:** conservar el nombre descriptivo de las notas, renombrar el APK firmado antes de subirlo y utilizar la URL efectiva del archivo publicado.

**Decisión:** resolver durante la preparación de la publicación. No requiere modificar el código de producto.

### R4 — Baja. Metadatos de versión del instalador con cinco componentes

**Archivos:** `desktop/installer.iss:46-47` y `desktop/installer.nsi:65-70`.

**Origen:** anterior a esta tarea.

El instalador generado presenta `FileVersion` y `ProductVersion` textuales `1.5.0.0.0`. El ejecutable de la aplicación presenta `1.5.0`.

**Escenario:** las propiedades del instalador muestran una numeración distinta de la aplicación, aunque identifican la misma versión. No afecta al `AppId` ni al comparador de actualizaciones.

**Propuesta mínima:** normalizar posteriormente los recursos de versión de Windows a cuatro componentes cuando la versión comercial tenga tres.

**Decisión:** tarea posterior. No bloqueante.

## 3. Coherencia de las versiones

### Android

Comparación directa con la etiqueta Git `v1.4.1` y el commit revisado.

| Propiedad | 1.4.1 publicada | 1.4.2 | 1.5.0 |
|---|---:|---:|---:|
| `versionCode` | 4 | 5 | 6 |
| `versionName` | 1.4.1 | 1.4.2 | 1.5.0 |
| Esquema Room | 3 | — | 4 |

He comprobado que se conserva `org.gipsybuho.recetasfamiliares` como `applicationId`.

El manifiesto generado de release contiene efectivamente `versionCode="6"` y `versionName="1.5.0"`.

El rango no modifica dependencias, configuración de firma, reglas ProGuard, R8, reducción de recursos, SDK ni dirección del servidor.

La actualización desde la 1.4.1 es compatible por identificación y numeración, condicionada a utilizar el certificado oficial correspondiente.

### Escritorio

| Elemento comprobado | Resultado |
|---|---|
| POM principal | `1.5.0` |
| POM reducido | `1.5.0` |
| `$AppVersion` | `1.5.0` |
| Imagen del asistente | `v1.5.0` |
| `Implementation-Version` del JAR empaquetado | `1.5.0` |
| Configuración generada de `jpackage` | `1.5.0` |
| Ejecutable de la aplicación | `1.5.0` |
| Nombre del instalador | `RecetasFamiliares-Instalador-v1.5.0.exe` |

La comparación binaria del BMP confirma dimensiones y cabecera idénticas. Cambian únicamente 104 píxeles, localizados en los dígitos de la versión.

El `AppId` de Inno Setup permanece idéntico al de `v1.4.1`. También se conservan el directorio de instalación y los privilegios de instalación por usuario.

Los valores antiguos de reserva `1.2` de `installer.iss:2` e `installer.nsi:10` quedan sustituidos por los parámetros enviados desde `build-installer.ps1:455,472`. No afectan al procedimiento normal revisado.

No he encontrado otro número antiguo activo que altere la versión comercial o el aviso de actualización.

## 4. Actualización desde la 1.4.1

### Migración de Android

Comprobaciones realizadas:

- `RecetasDatabase.kt:19` declara el esquema 4.
- `AppContainer.kt:100-103` conserva el nombre de la base y registra `MIGRATION_3_4`.
- `AppContainer.kt:118` contiene la migración explícita desde el esquema 3.
- El esquema histórico `3.json` coincide con el de la etiqueta publicada.
- `UpgradeSyncTest.kt:169-185` reconstruye una base de versión 3 y la abre mediante el procedimiento real de la aplicación.

Los resultados XML existentes acreditan dos pruebas correctas de `ShoppingVersionMigrationTest` y seis de `UpgradeSyncTest`.

La cobertura automática aporta evidencia específica del salto 3→4. La prueba comunicada de actualización desde la 1.4.2 con firma de depuración aporta cobertura adicional del comportamiento de la release.

**Reserva:** sigue pendiente la actualización directa de una instalación oficial 1.4.1 mediante el APK oficial 1.5.0. Es recomendable realizarla antes de distribuir.

Mantengo fuera de esta revisión los riesgos previamente aceptados H25, H26, H27 y R23–R26. R6 continúa en el sprint 2.2. El cambio revisado no modifica su implementación.

### Aviso de versión nueva

He comprobado la cadena completa mediante lectura de código.

| Plataforma | Lectura de la versión instalada |
|---|---|
| Android | `RecetasApp.kt:418` utiliza `BuildConfig.VERSION_NAME`. |
| Escritorio | `AppVersion.java:18` utiliza `Implementation-Version` del JAR. |
| Backend | `AppVersionController.java:26-48` obtiene versión y URL de cada plataforma. |

Ambos comparadores evalúan numéricamente los componentes de la versión. Para los valores revisados, `1.5.0` supera a `1.4.1` y `1.4.2`. Una instalación `1.5.0` no debería anunciarse a sí misma.

Android ya disponía de esta funcionalidad en la etiqueta `v1.4.1`. Es correcta la eliminación de la afirmación contraria en la guía de publicación.

La comprobación funcional del aviso sigue pendiente.

## 5. Validación ejecutada

**Comprobaciones propias en solo lectura:**

- Comparación directa del rango Git y contraste con el parche proporcionado.
- `git diff --check` sin incidencias.
- Comparación con la etiqueta `v1.4.1`.
- Verificación SHA-256 de la evidencia entregada y de su copia registrada. Ambas coinciden con la huella solicitada.
- Inspección del manifiesto Android generado, metadatos de release y `mapping.txt`.
- Confirmación de que R8 conserva los nombres de `AuthResponseDto`, `AppVersionDto` y `PlatformReleaseDto`.
- Lectura del manifiesto del JAR empaquetado, configuración de `jpackage` y propiedades de los ejecutables.
- Comparación de los BMP de ambos commits.
- Recuento independiente de los XML de pruebas existentes.
- Consulta de las tres colas de revisión mediante Node 24.
- Lectura del resultado de escaneo aportado.

| Suite | Pruebas | Fallos | Errores | Omitidas |
|---|---:|---:|---:|---:|
| Android | 284 | 0 | 0 | 0 |
| Escritorio | 177 | 0 | 0 | 1 |

La prueba omitida pertenece a `TokenVaultTest` y figura deshabilitada en Windows 11.

El escaneo aportado registra cero hallazgos de Semgrep y tres coincidencias no verificadas de TruffleHog correspondientes a ejemplos de prueba conocidos. Ningún bloqueante comunicado.

### Validación no ejecutada personalmente

- Compilaciones y suites de pruebas. He inspeccionado sus resultados existentes.
- Semgrep y TruffleHog. He revisado la salida aportada.
- Pruebas de emulador y sincronización descritas por el implementador.
- Firma oficial, instalación en móvil real y actualización directa del APK publicado.
- Arranque del lanzador Windows, instalación sobre la 1.4.1 y prueba funcional del aviso.
- `--authorship` y `--gate`, porque su comprobación histórica puede crear almacenamiento temporal para `merge-tree`, incompatible con la restricción expresa de solo lectura.
- Auditoría OWASP independiente. El alcance es una revisión de numeración y empaquetado sin cambios de lógica, dependencias o superficie web. No declaro un resultado de conformidad OWASP.

No he modificado archivos, realizado commits, lanzado subagentes ni consultado informes de otros revisores de esta tarea.

## 6. Decisión de entrega

| Acción | Decisión |
|---|---|
| Aprobar el cambio de versión | Sí, con reservas. |
| Solicitar la firma oficial de Android | Sí. |
| Distribuir el APK | Pendiente de firma oficial y comprobación de actualización. |
| Publicar Windows | Pendiente de validar el ejecutable y la instalación sobre 1.4.1. |
| Anunciar la versión desde el servidor | Después de verificar los archivos publicados y sus enlaces. |
| Integrar en `main` | Pendiente del resto de requisitos de gobernanza y autorización del usuario. |

**Bloqueantes del cambio revisado: 0.** Las reservas documentales y de metadatos pueden tratarse posteriormente. El arranque del ejecutable Windows debe quedar resuelto antes de su distribución.

**Revisión pendiente:** Google Antigravity, notas de versión y comunicación a la familia, según el registro consultado.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
