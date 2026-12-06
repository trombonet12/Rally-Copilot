# Grupos de amigos sin servidor

> Propósito: preparar el bloque colaborativo 2.x (grupos, sesión en vivo y walkie) sin servidor propio · Audiencia: agente principal y usuario · Actualizado: 2026-12-06 · Relacionado: [DECISIONES.md § H33–H47](../DECISIONES.md#h33h47-tras-usar-la-v180-y-plan-colaborativo-con-fable-2026-12-02), ROADMAP.md § H37–H41, H46 y H47

> **Nota (2026-12-06): lo que se hizo de verdad en la 2.0–2.2.** Este informe es la propuesta previa; donde difiere, manda DECISIONES § v2.0 y § v2.2 y el código.
> - **Walkie:** notas AAC-LC mono de 16 kHz, no Opus (`MediaRecorder` no genera Opus con `minSdk` 26); no hay `libopus`. Máximo 10 s y 60 KiB cifrados.
> - **Relays:** Nostr en `relay.primal.net`, `relay.nostr.net` y `nos.lol` (medido en [relays.md](relays.md)); la sesión en vivo usa eventos efímeros en los dos primeros. MQTT quedó descartado: los brokers públicos no conectan o son solo para pruebas.
> - **Copia e identidad:** la clave privada vive cifrada con AES-GCM del Keystore y la copia de seguridad lleva la identidad y las claves de grupo **en claro** (riesgo aceptado por Joan), no «cifradas con la clave de la copia». Room v26 trae las tablas de grupos.
> - **Moderación:** desde la v2.2 hay «Bloquear» (solo en tu móvil) y «Regenerar invitación» (grupo nuevo con clave nueva); antes solo se podía salir.
> - **Sesión en vivo:** liderazgo cedible; con ruta, el seguidor recalcula hacia el coche del líder. Dependencias añadidas: OkHttp, ZXing y CameraX.
> - **Cobertura de pruebas:** la sesión con dos móviles reales solo se ha probado en tests.

Análisis de Fable 5.2 (2026-12-02), resumido. Los límites de relays y brokers públicos van de memoria: `VERIFICAR` con la prueba real de H39.

## Contexto
Joan quiere:
- tiempos compartidos con amigos;
- una sesión en vivo donde los coches se ven entre sí y comparten tiempos de tramo;
- ruta con líder;
- walkie.

Todo sin servidor propio, ni cuentas, ni ranking global. La app sigue offline por defecto, es GPL-3.0 y no usa Google Play Services.

Lo que choca con decisiones anteriores:
- «Sin backend, cuentas ni funciones comunitarias» (2026-10-28). Se sustituye.
- La regla de H32 «nada premia la velocidad en carretera abierta». Se revierte solo dentro de los grupos.
- `docs/privacidad.md` y `docs/play.md`, que hay que rehacer: la posición sale del móvil (cifrada) y hay interacción entre usuarios.

**Lo que es imposible sin ningún servidor.** Dos móviles con datos móviles no se encuentran solos: las operadoras usan CGNAT. Sin servidor nuestro, la distancia se cubre con relays públicos de terceros. Una llamada de voz continua exigiría TURN o un servidor de medios.

## Modelo
- **Grupo**: un id más una clave secreta compartida por invitación (QR o enlace). Quien tiene la clave es miembro. Todo lo que sale del móvil va cifrado con ella.
- **Pasada compartible**:
  - celda de la rejilla, versión y huella de su geometría;
  - tiempo total y curva distancia-tiempo (las `marcas` de `CodecTramos`), sin coordenadas;
  - día, autor (clave pública) y firma.
- **Ranking del grupo**: la unión de las pasadas recibidas, calculada en Room. Fusionar es unir conjuntos: da igual el orden y el canal.
- **Identidad**: par de claves por instalación (ECDSA P-256 en Keystore, porque `minSdk` es 26). Viaja en la copia de seguridad.
- **Sesión en vivo**: un grupo «en directo». Sus tiempos son las mismas pasadas, entregadas al momento.
- **Pasada de una versión de datos distinta**: si la huella de la celda no coincide, queda en espera hasta que se actualicen los datos.

## Contrato v1 (H38–H41)
Fijado por el agente principal (2026-12-02) para que motor, app, página de invitación y relays encajen. Todo en UTF-8 y base64url sin relleno (`b64u`).

**Invitación**:
- Texto: `rc1.` seguido de `b64u(JSON {"v":1,"grupo":"<16 hex>","nombre":"…","clave":"<b64u 32 bytes>"})`.
- Enlace: `https://trombonet12.github.io/Rally-Copilot/unirse/#<texto>`. La invitación va en el fragmento, así que nunca llega a ningún servidor.
- Esquema propio: `rallycopilot://unirse#<texto>`. Es el que abre la página.
- QR: el mismo enlace.

**Identidad**:
- Par de claves ECDSA P-256. La clave pública se publica como SPKI X.509 en `b64u`.
- `autor` = 16 hex del SHA-256 de la clave pública.
- Se añaden un `seudonimo` (1–20 caracteres) y un `color` (ARGB, de una paleta de 8).
- En la app, la clave vive en el Keystore y viaja en la copia de seguridad: la copia lleva el par exportable cifrado con la clave de la copia.

**Pasada compartida**:
- Cuerpo canónico: JSON con las claves en este orden fijo, sin espacios: `{"v":1,"celda":…,"huella":…,"dia":"AAAA-MM-DD","totalMs":…,"marcas":[[dM,tMs],…],"autor":…,"seudonimo":…,"color":…}`.
- Las `marcas` llevan distancia y tiempo cada ~50 m y nunca coordenadas.
- La pasada firmada es `{"cuerpo":<cuerpo>,"clave":"<SPKI b64u>","firma":"<b64u ECDSA-SHA256 DER sobre los bytes del cuerpo>"}`.
- Se rechaza si la firma no valida, si `autor` no coincide con la clave o si las marcas no son monótonas.

**Mensaje de grupo**:
- Formato: `b64u(nonce 12 bytes ‖ AES-256-GCM(clave = HKDF-SHA256(clave del grupo, info "rallycopilot-grupo-v1"), JSON {"tipo":"pasada"|"miembro","contenido":…}))`.
- Un mensaje `miembro` lleva `{autor, clave, seudonimo, color}` firmado como una pasada.

**Paquete de sincronización** (archivo `.rcgrupo`, también lo que viaja por Wi-Fi local):
- Formato: `{"v":1,"grupo":"<16 hex>","mensajes":["<mensaje>",…]}`.
- Fusionar es unir conjuntos: un mensaje repetido se ignora.

**Ranking**: por celda (con la misma `huella`), la mejor pasada de cada autor, ordenada por `totalMs`. Lo recibido se queda para siempre.

## Alternativas
| Transporte | Para | Pros | Contras |
|---|---|---|---|
| Archivo por el menú de compartir | Sincronizar el grupo | Sin infraestructura; Quick Share o Bluetooth del sistema; la app ya comparte GPX | Manual |
| QR | Invitar | Lleva la clave del grupo | ~1–2 KB; lector sin Play Services y permiso de cámara |
| Wi-Fi local (punto de acceso + descubrimiento en red) | Juntos y sin internet | Automático y sin Play Services | Código y pruebas solo para ese caso |
| Nostr (relays públicos) | Sincronizar a distancia | Eventos firmados y guardados; varios relays a la vez | Sin garantía de retención; los móviles republican lo que falte |
| Nostr, eventos efímeros | Sesión en vivo | No guarda nada | Límites de ritmo: un mensaje cada 2–3 s más estimación entre medias |
| MQTT público | Sesión en vivo | Ideal para telemetría | Brokers «de prueba», sin garantía |
| WebRTC | Voz o datos | Calidad | TURN con CGNAT; ~10 MB por ABI |
| Bluetooth propio / Wi-Fi Direct | Juntos | Sin red | Permisos nuevos; irregular entre fabricantes |

## Recomendación (aceptada por Joan)
- **Invitar**: QR o enlace.
- **Juntos**: archivo y Wi-Fi local.
- **A distancia**: Nostr cifrado, publicando en 2–3 relays a la vez. La lista de relays va en `rally-copilot-data` como archivo estático; un relay propio sería solo una URL más.
- **Sesión en vivo**: de 2 a 4 coches. Sin cobertura, la posición se estima sobre la carretera (`PosicionEstimada`) y a los ~60 s queda fija con «hace N s».
- **Walkie**: notas de voz cortas en Opus (~20 KB por cada 10 s), enviadas al soltar. Se usa con un botón o con «Copiloto, radio». La nota del copiloto siempre tiene prioridad sobre la radio.

## Consecuencias
- **Positivas**:
  - No hay base de datos central: Joan no custodia datos de nadie.
  - Sin anti-trampas ni moderación de seudónimos.
  - El RGPD queda mínimo: grupos privados y contenido cifrado.
- **Negativas**:
  - Las sesiones dependen de infraestructura ajena sin garantías.
  - Lo enviado no se puede borrar de los móviles de otros.
  - Dependencias nuevas, cada una con la skill dependency-add: WebSocket, firma secp256k1, lector de QR y libopus.
- **Seguimiento**:
  - H39 empieza con una prueba real de relays: límites, latencia y cortes con datos móviles en la Serra.
  - Comprobar cómo trata Play los datos cifrados de extremo a extremo en «Seguridad de los datos».

## ¿Afecta al producto?
Sí. Joan lo respondió en el chat el 2026-12-02 y quedó en DECISIONES.md.

## Fuentes
- Informe de Fable 5.2 en la sesión del 2026-12-02, a partir del código (`CodecTramos`, `EmparejadorTramosVia`, `ServicioNavegacion`) y de los docs del repo.
- Pendiente (`VERIFICAR`): políticas de los relays Nostr y de los brokers MQTT públicos, y la sección «Seguridad de los datos» de Play Console.
