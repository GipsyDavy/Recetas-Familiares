Commit: abf2c770324fb80fc6efa969406f469a72918d1a
Evidencia-SHA256: 727080a07f2b8755e83a32a650e977d8cba08b2e40e74b89ea4dce4ff984dfe5
Veredicto: APROBADA_CON_RESERVAS

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**

[Modelo recomendado: gpt-6.3-astra high]

**Tarea:** `rel-2026-12-22-v150` · Ronda 2 de 3 · Revisión independiente en solo lectura.

El host identifica la familia GPT-6, pero no permite confirmar el identificador exacto del modelo ni el esfuerzo efectivo.

**No encuentro bloqueantes para aprobar el cambio de versión ni para solicitar la firma oficial de Android.** Persisten reservas documentales sobre la ejecución consecutiva de los comandos de publicación y comprobaciones pendientes antes de distribuir los binarios.

## 1. Estado de las reservas anteriores

| Reserva | Severidad | Estado | Prueba |
|---|---|---|---|
| R1. Arranque del ejecutable Windows | Media | PARCIAL | El implementador acredita que el ejecutable empaquetado abrió su ventana en el segundo intento con el Java incluido. Sigue pendiente comprobar la actualización sobre Windows 1.4.1. |
| R2. Generación y firma del APK | Media | CERRADO | `docs/publicar-una-version.md:44-51` utiliza Gradle del PATH, advierte del APK sin firmar y remite a las comprobaciones de firma. Confirmada la disponibilidad de Gradle 9.5.1. |
| R3. Nombre del APK distribuido | Baja | CERRADO | `docs/publicar-una-version.md:56,68,97` y `docs/versiones/v1.5.0.md:34` coinciden en `RecetasFamiliares-v1.5.0.apk`. |
| R4. Metadatos de versión del instalador | Baja | ABIERTO | Inspección directa del instalador existente. `FileVersion` y `ProductVersion` siguen mostrando `1.5.0.0.0`. |

### R1. Arranque de Windows

La nueva comprobación aporta evidencia relevante porque ejercita el lanzador distribuido y su runtime incluido.

El primer intento fallido sigue sin explicación confirmada. No hay fundamento suficiente para atribuirlo al antivirus ni para concluir que existe un defecto reproducible del instalador.

**Decisión:** suficientemente acotado para aprobar esta tarea con reservas. Antes de distribuir Windows se debe comprobar la instalación encima de la 1.4.1, el arranque desde el acceso directo, la conservación de sesión y preferencias y la versión mostrada.

### R2. Generación y firma

La corrección documental resuelve el problema original.

He comprobado que:

- El Gradle disponible en el PATH corresponde a 9.5.1.
- `android/app/build.gradle.kts:6-12,39-52` mantiene la configuración condicional de firma.
- Están disponibles `apksigner.bat` y `aapt2.exe` de Build Tools 36.1.0.
- El APK existente sigue siendo `app-release-unsigned.apk`, según el directorio de salida y `output-metadata.json`.

La reserva documental queda cerrada. La firma efectiva sigue pendiente.

### R3. Nombre del APK

La secuencia de nombres es coherente una vez sustituido `<version>` por `1.5.0`.

| Etapa | Nombre |
|---|---|
| Salida firmada de Gradle | `app-release.apk` |
| Copia para distribución | `RecetasFamiliares-v1.5.0.apk` |
| Adjunto de GitHub Releases | `RecetasFamiliares-v1.5.0.apk` |
| URL de actualización Android | `RecetasFamiliares-v1.5.0.apk` |
| Notas para la familia | `RecetasFamiliares-v1.5.0.apk` |

El problema de directorio de trabajo descrito en R5 es independiente de la coherencia de los nombres.

### R4. Metadatos del instalador

Se mantiene el diagnóstico de la ronda anterior.

`desktop/installer.iss:46-47` añade `.0.0` a una versión comercial que ya tiene tres componentes. `desktop/installer.nsi:65-70` contiene una construcción equivalente.

**Decisión:** tarea posterior, conforme al alcance indicado por el usuario.

## 2. Hallazgos nuevos

### R5 — Media. Falta regresar a la raíz antes de crear la versión

**Archivo:** `docs/publicar-una-version.md:44-56,63-70`.

**Origen:** la transición incorrecta entre directorios ya existía. Esta ronda añade la ruta relativa del archivo de notas y mantiene el problema.

**Escenario:** siguiendo consecutivamente los pasos de la guía:

1. Se genera el instalador desde la raíz.
2. `cd android` sitúa la sesión en `android/`.
3. Gradle genera el APK.
4. `Copy-Item` utiliza correctamente rutas relativas a `android/`.
5. El paso 4 ejecuta `gh release create` con rutas relativas a la raíz del repositorio.

Si se conserva el directorio de trabajo, las rutas resultantes son incorrectas.

| Ruta que intentaría resolver | Resultado |
|---|---|
| `android/desktop/output/...` | Incorrecta |
| `android/android/app/build/...` | Incorrecta |
| `android/docs/versiones/v1.5.0.md` | Incorrecta |

Además, la guía cambia de PowerShell a Bash sin indicar expresamente desde qué carpeta abrir la segunda terminal. Las barras invertidas de continuación del comando Bash tampoco sirven como continuación en PowerShell.

**Propuesta mínima:** añadir al final del paso 3, después de las comprobaciones y la copia:

```powershell
cd ..
```

Indicar que el paso 4 se ejecuta en Bash desde la raíz del repositorio, sustituyendo `<version>` por `1.5.0`.

**Decisión:** corregir antes de utilizar la guía para publicar. No impide solicitar la firma ni aprobar la numeración.

### R6 — Media. El comando de generación de Windows presupone herramientas y rutas ausentes en el entorno revisado

**Archivos:** `docs/publicar-una-version.md:34-39`, `desktop/build-installer.ps1:58-78,88-113,306-311`.

**Origen:** anterior a esta tarea.

**Escenario:** una persona copia literalmente el comando de compilación de escritorio de la guía en la sesión actual.

He comprobado lo siguiente:

| Requisito | Resultado observado |
|---|---|
| `pwsh.exe` en el PATH | No localizado |
| JDK `21.0.11.10-hotspot` indicado en la guía | Ruta inexistente |
| JDK 21 con `jpackage.exe` | Disponibles versiones `21.0.13.10002` y `21.0.13.9` |
| `mvn` o `mvn.cmd` en el PATH | No localizado |
| Rutas alternativas de Maven declaradas por el script para NetBeans e IntelliJ | No existentes |

El script dispone de búsqueda alternativa de JDK, por lo que la ruta obsoleta por sí sola puede recuperarse. La ausencia de `pwsh` y de un Maven detectable impide reproducir literalmente el procedimiento en esta sesión.

La existencia del instalador demuestra que se consiguió empaquetar en un entorno preparado. No demuestra que una terminal nueva reúna esos requisitos.

**Propuesta mínima:** documentar la preparación del PATH para PowerShell 7 y Maven, y utilizar como ejemplo una ruta de JDK 21 instalada o indicar expresamente que debe sustituirse por la disponible.

**Decisión:** reserva de reproducibilidad documental. Puede resolverse en una tarea posterior o al preparar la terminal de publicación.

### R7 — Baja. El ejemplo del servidor conserva la versión antigua de escritorio

**Archivo:** `docs/publicar-una-version.md:93-98`.

**Origen:** los valores de escritorio son anteriores. Esta ronda actualiza únicamente los valores Android del mismo bloque.

**Escenario:** se copia el ejemplo completo durante la publicación conjunta de las dos aplicaciones. Android anunciaría la 1.5.0 y escritorio seguiría anunciando la 1.3.

En particular, una instalación de escritorio 1.4.1 no detectaría la 1.5.0 mediante ese ejemplo.

**Propuesta mínima:** actualizar también el ejemplo de escritorio a `1.5.0` y al nombre `RecetasFamiliares-Instalador-v1.5.0.exe`, conservando la instrucción de utilizar las URL reales de los adjuntos publicados.

**Decisión:** corregir o sustituir los valores antes del anuncio. No bloquea la firma ni la aprobación del build.

## 3. Comprobación del alcance desde la ronda 1

He comparado directamente los objetos Git de los dos commits, además de los parches facilitados.

| Árbol Git | Ronda 1 | Ronda 2 | Resultado |
|---|---|---|---|
| `android/` | `3b8b13322b188914b0bfd05aeca22bbadbc0ad4d` | `3b8b13322b188914b0bfd05aeca22bbadbc0ad4d` | Idéntico |
| `desktop/` | `44cfdc0eb60f1616d56b190f963f10b3ac35c651` | `44cfdc0eb60f1616d56b190f963f10b3ac35c651` | Idéntico |

El rango desde `0ebd640` comprende siete commits. Los cambios afectan exclusivamente a documentación, registro, evidencia e informes de revisión.

El parche `diff-ronda.patch` recoge los dos documentos modificados de producto y publicación. La comparación directa de Git confirma que los demás cambios son de coordinación.

**No hay cambios intermedios de código ni de build.**

En el rango completo desde `503eb35` se mantienen los resultados de la ronda anterior:

| Elemento | Cambio |
|---|---|
| Android `versionCode` | 5 → 6 |
| Android `versionName` | 1.4.2 → 1.5.0 |
| `desktop/pom.xml` | 1.4.1 → 1.5.0 |
| `desktop/dependency-reduced-pom.xml` | 1.4.1 → 1.5.0 |
| `desktop/build-installer.ps1` | 1.4.1 → 1.5.0 |
| Imagen del asistente | Mismo objeto binario revisado en la ronda 1 |

La etiqueta publicada `v1.4.1` contiene `versionCode=4`. La nueva numeración es creciente y conserva el identificador de aplicación.

No se modifican dependencias, configuración de firma, reglas R8, configuración de red, persistencia ni lógica de sincronización.

**Es técnicamente razonable reutilizar la evidencia de compilación release, emulador y empaquetado obtenida sobre `0ebd640`.** Los árboles completos de ambas plataformas permanecen idénticos.

Esta conclusión se limita a los artefactos y pruebas ya realizados. La futura compilación con la firma oficial requiere sus propias comprobaciones.

## 4. Procedimiento de publicación y firma

### Directorios y orden

| Operación | Directorio requerido | Evaluación |
|---|---|---|
| Generar instalador Windows | Raíz del repositorio | Ruta del script correcta. Reserva R6. |
| `cd android` | Raíz del repositorio | Correcto. |
| `gradle :app:clean :app:assembleRelease` | `android/` | Correcto. |
| Comprobar certificado y firma | `android/` | Correcto siguiendo `android-release.md:99-109`. |
| Comprobar APK no depurable | `android/` | Correcto con herramientas compatibles con la terminal. |
| Comprobar `mapping.txt` | `android/` | Correcto. |
| Copiar APK con nombre descriptivo | `android/` | Correcto si se ha generado el APK firmado. |
| Guardar APK y mapping fuera del repositorio | Antes de otra compilación | Correcto. |
| Crear la versión con `gh` | Raíz del repositorio, en Bash | Falta explicitar la transición. R5. |
| Configurar el anuncio | Después de verificar los adjuntos | Revisar el ejemplo de escritorio. R7. |

Al consultar `android-release.md` desde el paso 3 de la guía general debe utilizarse directamente el bloque de comprobaciones de las líneas 99-109. Repetir su `cd android` desde dentro de `android/` produciría otra ruta incorrecta.

Los ejemplos de esa sección están escritos en Bash. En Windows deben utilizarse los ejecutables correspondientes y la sintaxis de la terminal elegida.

### Comprobaciones exigibles al APK definitivo

Antes de distribuir, verificar sobre la compilación oficial:

1. `apksigner verify --print-certs` termina correctamente.
2. El SHA-256 del certificado coincide con `docs/android-release.md:54`.

```text
CB:92:93:26:90:F3:22:45:00:B0:EB:E9:54:02:FC:16:47:59:D5:88:37:65:D7:9F:70:AE:3A:48:79:BD:3E:E7
```

3. `aapt2 dump badging` termina correctamente y su salida no contiene `application-debuggable`.
4. El paquete es `org.gipsybuho.recetasfamiliares`, con `versionCode=6` y `versionName=1.5.0`.
5. `AuthResponseDto` conserva su nombre en el mapping de esa misma compilación.
6. Se conserva el `mapping.txt` correspondiente al APK distribuido.
7. Se comprueba la actualización directa de una instalación oficial 1.4.1 en un móvil real, incluyendo una petición autenticada y la conservación de los datos.

Es importante comprobar que `aapt2` se ejecutó correctamente. Una búsqueda sin coincidencias tampoco mostraría resultados si la herramienta anterior hubiera fallado.

### Aviso previo a la actualización

He contrastado la justificación técnica de H3 con las fuentes facilitadas de la 1.4.1:

- `RecetasViewModel.kt:631-637` ejecuta `pullOnce()` al refrescar.
- `RecetasViewModel.kt:664-671` programa el trabajo periódico cada 30 minutos con conexión requerida.
- `SyncWorker.kt:18` ejecuta `pushThenPull()`.
- `SyncWorker.kt:27-32` contempla reintentos ante errores.

La indicación de esperar alrededor de una hora con conexión está justificada como medida de precaución. Deslizar hacia abajo no garantiza la subida.

La espera tampoco garantiza por sí sola que el trabajo periódico se haya ejecutado correctamente. La revisión de la comunicación de este riesgo corresponde al ámbito asignado a Antigravity.

## 5. Validación ejecutada

### Comprobaciones propias en solo lectura

- Comparación directa del rango completo y del rango incremental mediante Git.
- Inspección de los archivos afectados por cada commit desde la ronda anterior.
- Comparación de los identificadores de árbol Git de Android y escritorio.
- Contraste con `diff-ronda.patch`, `diff-tarea.patch` y `log.txt`.
- `git diff --check` sobre los archivos de producto y documentación de publicación, sin incidencias.
- Lectura de la guía completa de publicación y de `android-release.md` en el commit revisado.
- Comprobación de las rutas de compilación y disponibilidad de herramientas.
- Inspección del APK existente mediante sus metadatos de salida.
- Inspección de `mapping.txt`, que conserva `AuthResponseDto`.
- Inspección de las propiedades del instalador Windows.
- Contraste de la sincronización de la 1.4.1 con las fuentes facilitadas.
- Consulta de las tres colas de revisión con Node 24.24.0.
- Lectura del informe anterior de Codex y del resultado de escaneo aportado.
- Recuento independiente de los XML de pruebas existentes.

### Integridad de la evidencia

He calculado el SHA-256 de los dos archivos:

- `.superpowers/revision-14/evidencia.json`
- `docs/operations/validation/rel-2026-12-22-v150.json`

Ambos coinciden exactamente con la huella solicitada.

El JSON declara el commit revisado, la base correcta, las seis rutas de la tarea y los dos perfiles de pruebas con código de salida cero.

El HEAD local consultado es `8826428`. Sus diferencias respecto al commit objeto de revisión se limitan al registro, al relevo y a la evidencia actualizada.

### Resultados de pruebas existentes

| Plataforma | Pruebas | Fallos | Errores | Omitidas |
|---|---:|---:|---:|---:|
| Android | 284 | 0 | 0 | 0 |
| Escritorio | 177 | 0 | 0 | 1 |
| **Total** | **461** | **0** | **0** | **1** |

El recuento independiente coincide con el comunicado.

### Escaneo aportado

| Herramienta | Resultado registrado |
|---|---|
| Semgrep | 0 hallazgos con cinco paquetes locales de reglas. |
| TruffleHog | 3 coincidencias no verificadas en ejemplos conocidos de pruebas y documentación. |
| Bloqueantes | 0 |

He revisado la salida facilitada. No he ejecutado de nuevo los escáneres.

## 6. Validación no ejecutada personalmente

Por la restricción expresa de solo lectura y el alcance de esta revisión:

- Compilaciones de Android y escritorio.
- Ejecución de las suites de pruebas.
- Generación del instalador y apertura del ejecutable empaquetado.
- Repetición del ensayo de emulador sobre la 1.4.2.
- Firma oficial y verificación del APK definitivo.
- Instalación en móvil real sobre la 1.4.1 oficial.
- Instalación de Windows 1.5.0 sobre la 1.4.1.
- Comprobación funcional del aviso de versión nueva.
- Creación de la versión en GitHub y descarga de sus adjuntos.
- Modificaciones del servidor o comprobaciones de producción.
- `--authorship` y `--gate`, por la posibilidad de escritura temporal durante la comprobación histórica.
- Auditoría independiente de conformidad OWASP. El cambio no introduce lógica, dependencias ni superficie web. Se han revisado los aspectos aplicables de integridad, empaquetado y firma, sin declarar un resultado global de conformidad.

No he modificado archivos, realizado commits, lanzado subagentes ni consultado los informes de otros revisores de esta tarea.

## 7. Decisión de entrega

| Acción | Decisión |
|---|---|
| Aprobar el cambio de versión 1.5.0 | **Sí, con reservas.** |
| Solicitar al propietario la firma oficial de Android | **Sí.** |
| Repetir el ensayo anterior por los cambios documentales | No resulta necesario. |
| Distribuir el APK actual | No. Está sin firmar. |
| Distribuir el APK oficial | Pendiente de comprobaciones de firma y actualización real. |
| Publicar Windows | Pendiente de validar la actualización sobre la 1.4.1. |
| Ejecutar literalmente la guía de publicación | Corregir o tener en cuenta R5 y R6. |
| Anunciar la versión desde el servidor | Verificar enlaces, versiones y R7 previamente. |
| Normalizar los metadatos del instalador | Tarea posterior, R4. |
| Integrar en `main` | Pendiente de los requisitos de gobernanza y autorización del usuario. |

Los riesgos previamente aceptados H25, H26, H27 y R23–R26 permanecen fuera del alcance de esta revisión. P1–P4 e iOS quedan igualmente fuera por decisión del usuario.

**Bloqueantes del cambio revisado: 0.**

**Revisión pendiente:** Google Antigravity, ronda 2, exactitud de las notas y comunicación a la familia, según el registro consultado.

La evidencia disponible sigue siendo suficiente para solicitar la firma oficial. Las reservas identificadas condicionan la preparación y distribución de la versión, sin exigir cambios adicionales en el código de producto ni en su configuración de build.

> **[Agente: Codex | Modelo: DESCONOCIDO | Esfuerzo: DESCONOCIDO | Nivel: H]**
