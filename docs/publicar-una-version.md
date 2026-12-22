# Publicar una versión nueva

Procedimiento manual para repartir una versión de Desktop o de Android a la familia. Los binarios se
alojan en **GitHub Releases**: no consumen disco ni tráfico del VPS y el enlace es estable.

Al terminar, quien tenga la aplicación abierta verá al arrancar un aviso con la versión nueva y el
enlace de descarga. El aviso lo dispara `GET /api/v1/app-version`, que lee las variables de entorno
del paso 6: **mientras no las actualices, nadie se entera de nada.**

---

## 1. Subir el número de versión

**Desktop** — los dos ficheros, y tienen que coincidir:

- `desktop/pom.xml` → `<version>`
- `desktop/build-installer.ps1` → `$AppVersion`

`desktop/dependency-reduced-pom.xml` lo regenera Maven al empaquetar: se versiona con el mismo número.

La aplicación lee su propia versión del manifiesto del JAR (`Implementation-Version`, que Maven
rellena desde el `pom.xml`). Si los dos números no coinciden, el instalador se llamará de una forma y
la aplicación se creerá otra cosa.

**Android** — en `android/app/build.gradle.kts`:

- `versionCode` → **incrementar siempre en 1**. Es un entero, no se ve en ningún sitio y es lo único
  que Android mira para saber que es una actualización. Sin incrementarlo, el APK nuevo no se instala
  encima del viejo.
- `versionName` → el que verá la gente, por ejemplo `"1.1.0"`.

## 2. Generar el instalador de Desktop

Desde la raíz del repositorio, con PowerShell 7 y Maven (`mvn`) en el `PATH`. En este equipo `mvn` no está: hay un Maven 3.9.11 en
`%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.11\<hash>\bin`. Cambia la ruta del JDK 21 por la que tengas instalada:

```powershell
pwsh -File desktop/build-installer.ps1 -JdkPath "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
```

Sale en `desktop/output/RecetasFamiliares-Instalador-v<version>.exe`. El `-JdkPath` es obligatorio:
`jpackage` necesita el JDK 21 concreto, y en esta máquina hay varios JDK en el `PATH`.

## 3. Generar el APK de Android

```powershell
cd android
gradle :app:clean :app:assembleRelease
```

Se usa el `gradle` del `PATH`: el `./gradlew` del proyecto apunta a un ZIP local que puede no estar. Sale en
`android/app/build/outputs/apk/release/app-release.apk`, firmado con el keystore de `android/keystore.properties`. Si sale
`app-release-unsigned.apk`, falta ese archivo y el APK no sirve para repartir. Comprueba la firma como explica
[android-release.md](android-release.md).

**Cópialo con el nombre que verá la familia**, el mismo que dicen las notas de la versión:

```powershell
Copy-Item app/build/outputs/apk/release/app-release.apk app/build/outputs/apk/release/RecetasFamiliares-v<version>.apk
```

**Guarda el `mapping.txt` de esa compilación junto al APK que repartas**, fuera del repositorio. Se
regenera en cada build y solo sirve para el APK con el que salió: sin él, una traza de error de esa
versión es ilegible.

Vuelve a la raíz del repositorio con `cd ..`: el paso siguiente usa rutas desde allí.

## 4. Crear la release

En Git Bash, desde la raíz del repositorio y cambiando `<version>` por el número:

```bash
gh release create v<version> \
  "desktop/output/RecetasFamiliares-Instalador-v<version>.exe" \
  "android/app/build/outputs/apk/release/RecetasFamiliares-v<version>.apk" \
  --title "v<version>" \
  --notes-file docs/versiones/v<version>.md
```

Copia después la URL de cada fichero desde la página de la release: son las que van en el paso 6.

## 5. Comprobar antes de anunciarlo

Descarga el instalador **desde la release**, no desde tu disco, y ejecútalo encima de tu instalación
actual. Debe:

- actualizar sin pedirte desinstalar nada,
- conservar tu sesión iniciada y tus preferencias,
- arrancar y mostrar la versión nueva en Ajustes → Acerca de.

## 6. Decirle al servidor que existe

El servidor rechaza a `root` por SSH (`PermitRootLogin no`). Entrar por la consola web de Hetzner, con el usuario del servidor.
El teclado sale en inglés: `loadkeys es` lo pone en español. Guardar antes una copia, que contiene secretos y no sale del servidor:

```bash
loadkeys es
cp -p /etc/recetas-familiares/backend.env /etc/recetas-familiares/backend.env.antes
nano /etc/recetas-familiares/backend.env
```

Deben quedar estas cuatro líneas, con la versión nueva:

```
APP_UPDATE_DESKTOP_VERSION=1.5.0
APP_UPDATE_DESKTOP_URL=https://github.com/GipsyDavy/Recetas-Familiares/releases/download/v1.5.0/RecetasFamiliares-Instalador-v1.5.0.exe
APP_UPDATE_ANDROID_VERSION=1.5.0
APP_UPDATE_ANDROID_URL=https://github.com/GipsyDavy/Recetas-Familiares/releases/tag/v1.5.0
```

```bash
systemctl restart recetas-backend
```

**Las URL tienen que ser `https`.** Desktop ignora en silencio cualquier otra cosa: es la defensa
para que un backend comprometido no pueda mandar a nadie a un `file://` ni a un `http://`.

## 7. Verificar

```bash
curl -s https://recetas.167.233.213.242.sslip.io/api/v1/app-version
```

Debe devolver las versiones que acabas de poner. Si devuelve `{"desktop":null,"android":null}`, falta
alguna de las cuatro variables o el servicio no se ha reiniciado.

---

## Cómo se instala una actualización, para explicárselo a la familia

**No hay que desinstalar nada, ni en Windows ni en Android.** Se instala encima y se conserva todo:
sesión, preferencias y datos.

- **Windows**: ejecutar el instalador nuevo. Inno Setup reconoce la instalación anterior por el
  `AppId` fijo de `installer.iss` y actualiza en la misma carpeta. Instala por usuario, no pide
  administrador. **SmartScreen avisará** porque el instalador no está firmado: hay que pulsar
  *Más información → Ejecutar de todos modos*.
- **Android**: instalar el APK nuevo encima. Funciona porque va firmado con el mismo keystore y con
  un `versionCode` mayor. Android pedirá permiso para instalar desde esa fuente la primera vez.

Desinstalar antes solo haría falta si cambiara el `AppId` de Windows o la firma de Android. No es el
caso, y hacerlo perdería la sesión.

## Lo que este procedimiento todavía no hace

- **No es automático.** Generar, subir y actualizar las variables es manual. Automatizarlo en la CI es
  un sprint pendiente.
- **Nadie descarga por ti.** El aviso abre el navegador en la página de descarga; instalar lo hace la
  persona. Es deliberado: que la aplicación descargue y ejecute binarios sería una superficie de
  ataque nueva a cambio de ahorrar un clic.
