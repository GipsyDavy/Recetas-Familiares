# Lecciones operativas

Lo aprendido en sesiones reales que cualquier agente necesita saber. No cambia las normas de [AGENTS.md](../../AGENTS.md):
si lo contradice, manda `AGENTS.md`. Sin secretos ni contraseñas: dónde se guardan las credenciales lo sabe el usuario.
Leerlo al empezar y tras cada compactación de contexto.

## 1. GitHub y CI

- `main` está protegida por un ruleset que exige PR y cuatro checks (backend, android, desktop en Ubuntu y en
  Windows). **`gh pr merge --admin` no salta un ruleset.** El ruleset lo cambia solo el usuario desde Settings → Rules.
- **Un filtro `paths` en `pull_request` más un check obligatorio bloquea las PR** que no tocan esa área: el check se
  queda en `expected` para siempre. Los workflows de producto no filtran `paths` en `pull_request`.
- **El `paths` del `push` de `backend-ci-cd.yml` no se toca**: es lo que impide que un commit ajeno al backend
  despliegue en producción.
- En `pull_request`, GitHub evalúa los workflows desde la rama de la PR: un arreglo de CI dentro de la PR bloqueada
  se valida a sí mismo.
- `Dependency Audit` es un cron semanal (lunes), no un check de PR.
- La CI de gobernanza no corre en pushes a `main`. En ramas de trabajo es informativa; en las PR hacia `main` ejecuta
  `--gate`, que solo bloquea si el usuario lo marca como check obligatorio en el ruleset.

## 2. Pruebas y evidencia

- **Un test verde no prueba nada por sí solo** si el código ya existía: comprobar que puede ponerse rojo. Si la
  mutación desactivaría un control de seguridad, invertir la aserción contra el código intacto en lugar de mutar
  producción, y restaurar.
- `gradle test` puede responder `UP-TO-DATE` sin ejecutar nada: usar `--rerun-tasks` y contar los XML de resultados.
  `assembleDebug` también puede quedarse `UP-TO-DATE` con el APK borrado: poner `:app:clean` delante.
- El `gradlew` de Android apunta a un zip local y no es reproducible: usar el `gradle` 9.5.1 del PATH.
- Robolectric: `android/app/src/test/resources/robolectric.properties` fija `sdk=34` y una `Application` simple
  (la real abre el `AndroidKeyStore`, que Robolectric no tiene). `ModalBottomSheet` no se puede probar con
  Robolectric: extraer el contenido a un composable aparte y probar ese.
- Abrir la aplicación sigue siendo obligatorio para validar UI: hay fallos que los tests no ven (R8, Gson, textos que
  prometen iconos que ya no existen).
- Los tests de backend con `@SpringBootTest` necesitan `DB_TEST_URL`, `DB_TEST_USERNAME` y `DB_TEST_PASSWORD`; sin
  ellos fallan al arrancar el contexto, no en el assert.

## 3. Producción y datos

- Las escrituras destructivas en la base de datos de producción solo se hacen con orden expresa del usuario en la
  sesión en curso y una copia previa verificada (`AGENTS.md` §8). Las ejecuta preferiblemente el propio usuario, con el
  script exacto que prepara el agente: comprobación previa de solo lectura, cambio, verificación posterior y
  prohibiciones. Nunca trocear un script para sortear un bloqueo del clasificador. Después, verificar con consultas
  propias de solo lectura.
- Cuentas de prueba: crearlas por API con dominio `.test` y contraseña de 12 o más caracteres, y **darlas de baja al
  terminar** (`DELETE /api/v1/auth/account`). Comprobar después que el login devuelve 401. Guardar sus datos en un
  archivo temporal hasta confirmar la baja y borrar ese archivo en un comando aparte.
- Health del backend: `/api/v1/health`. `/actuator/health` responde 401.
- `localhost:5432` en el PC del usuario es otra base de datos ajena al proyecto. La de Recetas está en Hetzner por
  WireGuard.

## 4. Clientes

- Android en emulador: AVD `Pixel_9_Pro`. Las capturas son 1280x2856 y se muestran a 896x2000: multiplicar por 1,43 las
  coordenadas leídas antes de `adb shell input tap`. Cerrar el teclado (`keyevent 4`) antes de pulsar botones. El
  paquete debug lleva sufijo `.debug` y la Activity no. Instalar release sobre debug falla: desinstalar antes.
- Desktop: la URL del servidor vive en `HKCU:\Software\JavaSoft\Prefs\recetas` (`api.base.url`); `-Dapi.base.url` con
  `mvn javafx:run` no llega a la app. La GUI se puede pilotar con `user32.dll` desde un script `pwsh -File` (nunca
  `-Command`); el popup de un `ComboBox` es una ventana aparte.
- Arrancar el backend desde Bash, no PowerShell, si hay caracteres especiales en argumentos.

## 5. Seguridad local

- Semgrep no puede descargar packs porque el antivirus intercepta TLS: se usan reglas locales actualizadas con
  `scripts/security/update-semgrep-rules.ps1`. Binarios y reglas viven fuera del repo.
- `scripts/security/run-security-scan.ps1`: salida 0 limpio, 1 bloqueante, 2 herramienta ausente. Los hallazgos de
  TruffleHog `https://user:pass@example.test` en tests son falsos positivos conocidos.

## 6. Agentes

- El informe final de un subagente puede llegar truncado o sustituido por un texto genérico. Pedir el reenvío íntegro
  al mismo agente antes de aceptarlo.
- No dar por bueno el informe de otro agente: contrastar con el código y con comprobaciones propias.
- La variante de gobernanza de la rama `archivo/gov-antigravity-2026-09-17` es histórica: contiene un lanzador con
  `--allow-dangerously-skip-permissions` y comandos que no existen en este proyecto. No ejecutarla.
