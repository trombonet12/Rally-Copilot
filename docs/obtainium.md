# Release Android y Obtainium

> Propósito: publicar el APK firmado en GitHub e instalarlo y actualizarlo en el móvil con Obtainium · Audiencia: Joan · Actualizado: 2026-12-06 · Relacionado: [pasos-manuales.md](pasos-manuales.md), [play.md](play.md), `.github/workflows/android.yml`

## Resumen
Rally Copilot se distribuye por **GitHub Releases** y, desde el 2026-12-02, también por **Google Play** (pistas interna y
`alpha`): cada versión menor sale a las dos a la vez desde el mismo push. El móvil de Joan sigue instalándola y
actualizándola con **Obtainium** desde GitHub Releases. El job `play` corre con la variable de repo `PLAY_HABILITADO=true`
(ver [play.md](play.md)); sin ella, solo se publica en GitHub.

Publicar una versión:
1. Subir `versionMinor` (o `versionMajor`) en `version.properties` y hacer commit.
2. Push a `main`, sin pedir permiso cuando el gate y los scripts están en verde (CLAUDE.md, `docs/MEMORIA.md` 2026-11-01).
   Joan también puede hacerlo. Nunca force-push (única excepción: la reescritura del historial que Joan autorizó el
   2026-12-06, DECISIONES § v2.2).
3. El workflow «Android» pasa el gate y, si `version.properties` cambió en ese push, ejecuta la release.
4. La release compila el APK y el AAB **sin firmar** (Gradle no ve el keystore), los firma en un paso aparte con
   `apksigner`/`jarsigner`, verifica la firma, el `applicationId` y el `versionCode`, y publica `v<major>.<minor>.<parche>` con estos archivos:
   - `rally-copilot-<versión>.apk`
   - `rally-copilot-<versión>.aab`
   - `checksums.txt`
5. El job `play` (solo con `PLAY_HABILITADO=true`) sube el AAB a la pista interna y lo promociona a la prueba cerrada
   (`alpha`) con las notas de `distribution/whatsnew/whatsnew-es-ES` (≤ 500 caracteres). Los secretos de firma y el de
   Play viven en el Environment `release`, limitado a `main`. Detalles y variables en [play.md](play.md).

Parches sin subir la versión menor: workflow «Android» → *Run workflow* en `main` con `publicar` activado. El
parche es el número de commits desde el último cambio de `version.properties`. El `versionCode` es el número total
de commits, así que siempre sube.

## Configurar Obtainium (una vez)
El repositorio es **público**, así que Obtainium no necesita token.
1. *Add app* → URL `https://github.com/trombonet12/Rally-Copilot`.
2. En las opciones de GitHub, filtro de APK `rally-copilot-.*\.apk` (para que ignore el `.aab`). Desactiva *Include
   prereleases*.
3. Instalar. Obtainium avisará de cada release nueva. Si quieres que actualice solo, activa *Background update
   checking* y, si tu Android lo permite, *Enable background updates*.

## Firma
- La clave es **propia de Rally Copilot**: no se reutiliza la de Sous Chef ni la de Trombito. Se crea una vez con
  `python -I scripts/crear-keystore.py` en `~/.rallycopilot/` y se sube a GitHub con
  `node scripts/subir-secretos-release.mjs`.
- Los secretos de firma y `PLAY_SERVICE_ACCOUNT_JSON` viven en el Environment `release` de GitHub, restringido a la
  rama `main`; los jobs `release` y `play` usan `environment: release`. Si hubiera que rehacerlo: crear el Environment
  (Settings > Environments > New environment > `release`, con *Deployment branches* = `main`), subir los secretos con
  `node scripts/subir-secretos-release.mjs --entorno release` y `node scripts/subir-secreto-play.mjs --entorno release`, y borrar después
  los secretos del mismo nombre del repositorio.
- Todas las versiones tienen que firmarse con la misma clave. Si se pierde, el móvil no deja actualizar encima: hay
  que desinstalar y se pierden los tramos guardados (salvo que antes hayas exportado la copia de seguridad desde Ajustes > Datos). **Haz copia de seguridad de `~/.rallycopilot/`** (VERIFICAR si ya está hecha).

### Huella del certificado de firma
**Huella SHA-256 del certificado:** `d188b18169401ade2f91c0a24c598f4dcf67ab199917aec9ba2afc0b834210d0` (comprobada en la v1.2.0 y la v1.3.2).

Sirve para comprobar la **primera instalación** (otro móvil, reinstalación): `checksums.txt` va en la misma release que
el APK y no protege si se compromete la cuenta; las actualizaciones ya las protege Android con la continuidad de firma.
Cómo obtenerla y compararla:
- De la release publicada: `apksigner verify --print-certs rally-copilot-<versión>.apk` y mirar
  `Signer #1 certificate SHA-256 digest`. La release también la escribe en el resumen del run del workflow «Android».
- Del keystore local (sin imprimir contraseñas en el chat): `keytool -list -v -keystore ~/.rallycopilot/<keystore>`
  y la línea `SHA256:` del certificado.
- En el móvil, antes de instalar un APK nuevo: la app AppVerifier (o `apksigner`) y comparar con la huella de aquí.
- Para que la release falle si el certificado cambia: variable de repo (o del entorno) `RELEASE_CERT_SHA256` con la huella.

## Obtainium y Play
No se pueden mezclar en el mismo móvil: Play firma con su propia clave (Play App Signing) y Android no deja
actualizar una instalación con otra firma. Hay que elegir un canal por móvil. Quien pase de Obtainium a Play tiene que
desinstalar, así que antes debe exportar la copia de seguridad (Ajustes > Datos) fuera de la carpeta de la app; la copia
lleva la identidad y las claves de los grupos ([privacidad.md](privacidad.md) § Copia de seguridad e identidad).

## Fallos habituales
- **«Falta el secret …» en la release:** no se han subido los secretos de firma (`node scripts/subir-secretos-release.mjs`).
- **«Release sin firma»:** en local, faltan las variables `RALLY_*`. Usa `node scripts/android-release.mjs`, que las
  carga de `~/.rallycopilot/release-signing.properties`. (CI compila con `-Prally.sinFirma=true` y firma después.)
- **Obtainium no ve la versión:** la release no se ha publicado. Comprueba que el push cambiaba `version.properties`,
  o lanza el parche a mano.
- **Volver a una versión anterior:** Android no instala un `versionCode` menor. Revierte el commit y publica otra vez:
  saldrá una versión con un `versionCode` mayor y el código anterior.
