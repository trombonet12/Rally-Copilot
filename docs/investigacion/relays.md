# Relays Nostr y brokers MQTT públicos para grupos y sesión en vivo

> Propósito: elegir con datos los servidores públicos para sincronizar el grupo (mensajes cifrados guardados unos días) y para la sesión en vivo de 2–4 coches (H39) · Audiencia: agente principal y usuario · Actualizado: 2026-12-02 · Relacionado: [DECISIONES.md § v2.0](../DECISIONES.md#v20-respuestas-previas-a-h37h47-2026-12-02-en-el-chat), [colaborativo.md](colaborativo.md), ROADMAP.md § H39

**Estado: MEDIDO** (prueba de 10 min del 2026-12-02, desde el PC por fibra; **no es el móvil**). Las políticas de la sección «Hechos» están verificadas contra páginas oficiales (consultadas el 2026-12-02). Las **medidas** salen de [relays-resultados.json](relays-resultados.json) (run `2d8b1657bf303285`, Node v22.23.5, win32/x64, Europe/Madrid). Pendiente: prueba desde móvil con datos en la Serra (`VERIFICAR`, H40) y retención con `--verificar` a 1 y 3–5 días. La recomendación se basa en esas medidas y en las políticas.

## Contexto
- Sin servidor propio, la distancia se cubre con relays públicos de terceros (CGNAT impide conexión directa). Ver [colaborativo.md](colaborativo.md) § Contexto y § Contrato v1.
- Dos usos distintos:
  - **(a) Sincronía de grupo**: mensajes `b64u(nonce ‖ AES-GCM)` de 1–4 KB (pasadas y miembros), guardados días, que los móviles republican si falta alguno. Nostr: kind regular o direccionable; MQTT: retained.
  - **(b) Sesión en vivo**: 2–4 coches, una posición cifrada cada 2–3 s (unos 150–250 B), sin guardar. Nostr: kinds 20000–29999; MQTT: QoS 0.
- Decisión previa (2026-12-02): relays públicos, 2–3 a la vez, se aceptan cortes; si no aguantan, se documenta con datos y se pregunta a Joan por un relay propio sin estado.
- La app es GPL-3.0, repartida a amigos de Joan; el tráfico real es de decenas de eventos por minuto por grupo, no de una red social.

## Alternativas
| Alternativa | Pros | Contras | Licencia | Madurez / versión verificada |
|---|---|---|---|---|
| Nostr · `wss://nos.lol` | Gratis y abierto; strfry; NIPs 1, 2, 4, 9, 11, 28, 40, 45, 70 y negentropy; «acepta notas salvo las spam» | Sin límites ni retención publicados; términos solo en un enlace externo (no legible); 6,7 % de pérdida en vivo por límite de ritmo | Software strfry (GPL-3.0); el servicio no publica licencia de uso | Prueba 10 min: 20/20 guardables, 20/20 persisten; vivo 6,7 % pérdida |
| Nostr · `wss://relay.damus.io` | Muy usado; strfry 1.1.0-158; mismas NIPs | **Borró toda la base** al actualizar strfry («relay is back. data is not»); sin retención garantizada; **baneado por ritmo** en la prueba | Ídem | Prueba 10 min: 0/20 guardables, vivo 100 % pérdida |
| Nostr · `wss://relay.primal.net` | strfry 1.1.3; mismas NIPs; relay público de Primal | Sin políticas publicadas | Ídem | Prueba 10 min: 0 % pérdida; 20/20 guardables y persisten |
| Nostr · `wss://nostr.mom`, `wss://offchain.pub`, `wss://relay.nostr.net`, `wss://relay.nos.social` | Listados como gratis y abiertos a escritura (fuentes no oficiales) | `offchain.pub` exige web of trust (95 % pérdida); `relay.nos.social` bloquea los kinds usados; `nostr.mom` no conecta | Ídem | Prueba 10 min: `relay.nostr.net` 0 % pérdida y 20/20 (bueno); los otros tres, descartados |
| Nostr · `wss://relay.snort.social` | Listado en guías | **503** en la consulta del 2026-12-02 | Ídem | No conecta en la prueba (descartado) |
| Nostr · `wss://relay.nostr.band` | Era un indexador | **Conexión rechazada** (ECONNREFUSED) el 2026-12-02; indexador, no relay general | Ídem | No conecta en la prueba (descartado) |
| Nostr · `wss://nostr.wine` | Calidad y filtros | **De pago**: admisión única de 18 888 sats (Lightning, on-chain o tarjeta vía Stripe); sin capa gratuita | Servicio comercial | Inviable para amigos sin cuenta |
| MQTT · `broker.hivemq.com` (WSS 8884, `/mqtt`) | Trivial, QoS 0 ideal para telemetría | Términos: «no usar en Production, Dev, Staging ni UAT»; «no configures aplicaciones o servicios de los que dependan otras personas»; puede desconectar o vetar en cualquier momento; límite de ritmo de conexión sin cifras | Servicio de HiveMQ · prueba 10 min: no conecta (A y B) | Terms del 2026-12-02 |
| MQTT · `broker.emqx.io` (WSS 8084, `/mqtt`) | MQTT 5, multirregión, QUIC | «Prototipar, aprender y probar»; mensajes visibles a todos; límites no publicados | Servicio de EMQX · prueba 10 min: no conecta (A y B) | Página del 2026-12-02 |
| MQTT · `test.mosquitto.org` (WSS 8081) | Operador sensato, puertos documentados | «No confíes en él para nada importante»; puede estar caído (WebSockets y TLS los primeros); «contacta si publicas con regularidad» | Servicio de Mosquitto · prueba 10 min: 0 % pérdida en QoS 0, retained 10/10 (solo pruebas) | Página del 2026-12-02 |

### Hechos
Cada hecho con su fuente (sección «Fuentes»).
- NIP-01: los kinds 1000–9999 son regulares y «se espera que se guarden»; 10000–19999 reemplazables (solo el último); 20000–29999 efímeros («no se espera que se guarden»); 30000–39999 direccionables (último por kind, autor y `d`). Rechazos: `OK` con `false` y prefijo `duplicate`, `pow`, `blocked`, `rate-limited`, `invalid`, `restricted`, `mute` o `error`.
- NIP-11 (documento del relay, `Accept: application/nostr+json`): `limitation` con `max_message_length`, `max_content_length`, `max_event_tags`, `max_subscriptions`, `min_pow_difficulty`, `auth_required` (NIP-42), `payment_required`, `restricted_writes`, `created_at_lower_limit` y `created_at_upper_limit`; todos opcionales.
- Los tres relays gratuitos más citados (nos.lol, relay.damus.io, relay.primal.net) corren **strfry** y anuncian las mismas NIPs, incluida la **NIP-40** (expiración): un evento con etiqueta `expiration` se purga solo, útil para «guardado unos días».
- Valores por defecto de strfry (`strfry.conf` en `master`, 2026-12-02): `maxWebsocketPayloadSize` 131072 B, `maxFilterLimit` 500, `maxSubsPerConnection` 200, `rejectEventsNewerThanSeconds` **900**, `rejectEventsOlderThanSeconds` 94 608 000, `rejectEphemeralEventsOlderThanSeconds` **60**, `ephemeralEventsLifetimeSeconds` 300, sin limitador de ritmo propio (se hace con un plugin `writePolicy` o un proxy). Cada operador puede haberlos cambiado: el NIP-11 de cada relay (en el JSON, campo `nip11`) muestra solo algunos. La prueba no tocó el límite de 60 s para efímeros viejos: los eventos se emitieron con la hora del PC y se aceptaron en nos.lol, relay.primal.net y relay.nostr.net; `VERIFICAR` con eventos antiguos.
- Consecuencia de esos valores por defecto: un evento efímero con `created_at` más de 60 s en el pasado, o más de 15 min en el futuro, se rechaza; el reloj del móvil importa. Los 4 KB de cada mensaje caben de sobra en 128 KB.
- Retención: relay.damus.io borró su base entera en una actualización y avisa de que ya lo hizo antes; «tus notas viven en cada otro relay donde las publicaste». No hay retención garantizada en ningún relay gratuito: los móviles deben republicar.
- Los relays públicos gratuitos suelen tener limitadores de ritmo y filtros antispam decididos por cada operador (guía de desarrollo de la comunidad Nostr, no oficial). nos.lol se describe a sí mismo como «acepta notas, salvo las spam».
- nostr.wine es de pago (18 888 sats, pago único). eden.nostr.land figura igual en una guía no oficial. En la prueba, nostr.wine rechazó todos los eventos con «restricted: sign up at nostr.wine» (`payment_required` y `restricted_writes` en NIP-11).
- HiveMQ público: sin compromiso de disponibilidad, puede actualizarse y perder mensajes, puede desconectar o vetar, y prohíbe usarlo en producción o en aplicaciones de las que dependan otras personas.
- EMQX público: solo prototipos y pruebas; «todos los mensajes son visibles». Mosquitto público: libre para cualquier aplicación pero sin confiar en él; nada sensible; «contactar si se publica con regularidad»; no menciona límites numéricos ni retained.
- Ni HiveMQ, EMQX ni Mosquitto publican límites numéricos de tamaño, ritmo o retained para sus brokers públicos.

### Incertidumbres
- Resuelto en parte: el NIP-11 JSON sí se leyó (`fetch` con `Accept: application/nostr+json`). Tamaño máximo por mensaje: nos.lol 131 072 B, relay.primal.net 1 000 000 B, relay.nostr.net 262 144 B. PoW 0 y sin NIP-42 en nostr.wine; el resto no publica numéricos de ritmo.
- `VERIFICAR`: si el baneo de relay.damus.io y los «slow down» de nos.lol (17 en vivo) vienen de la ráfaga inicial de 10/s o del tráfico de 1 cada 2 s. Los límites de ritmo numéricos siguen sin publicarse.
- Resuelto: nos.lol, relay.primal.net y relay.nostr.net aceptan los kinds 21777, 4242 y 30078; relay.nos.social los bloquea («blocked: kind not allowed»).
- `--autotest` (firma BIP-340 contra los vectores oficiales 0 y 1) pasó el 2026-12-02 antes de la prueba en red.
- `VERIFICAR`: latencia, pérdidas, cortes y persistencia desde un móvil con datos móviles en la Serra; la prueba desde el PC no los representa.
- `VERIFICAR`: si varios móviles detrás del mismo CGNAT comparten límite de ritmo por IP.
- Las fuentes marcadas «no oficial» (nostr.co.uk, nostr-relays.com, nostr-tools.com, nostr.watch) son listas de terceros: no verificadas.

## Resultados de la prueba
Ejecutada el 2026-12-02 (10 min, 17:49–18:00 UTC, es decir 18:49–19:00 en Madrid; desde el PC por fibra). Datos completos en [relays-resultados.json](relays-resultados.json). Comandos (Node >= 22, desde la raíz del repo; usan WebSocket y `fetch` nativos, sin dependencias):

```
node scripts/prueba-relays.mjs --autotest                    # firma BIP-340 contra los vectores oficiales (sin red)
node scripts/prueba-relays.mjs --minutos 1 --solo nos.lol    # humo
node scripts/prueba-relays.mjs --minutos 10                  # prueba completa: escribe docs/investigacion/relays-resultados.json
node scripts/prueba-relays.mjs --verificar build/relays/estado-2d8b1657bf303285.json    # al día siguiente y a los 3-5 días: ¿siguen los mensajes? (run de 2026-12-02)
node scripts/prueba-relays.mjs --verificar build/relays/estado-2d8b1657bf303285.json --borrar   # última vez: NIP-09 y retained vacíos
```

Tabla de resultados (de `relays-resultados.json`). «Vivo» = efímeros 21777, 300 eventos a 1 cada 2 s. «Guardables» = regular 4242 + direccionable 30078, 20 por relay (10 + 10). Ráfaga inicial de 20 eventos a 10/s, aparte. Latencia = A → relay → B en el mismo proceso.

| Candidato | Conexión ms | Vivo: env → rec (pérd %) | Latencia p50 / p95 ms | Regular y direccionable aceptados (1/2/4 KB) | Persisten tras reconectar | Cortes A/B | Rechazos y límites |
|---|---|---|---|---|---|---|---|
| nos.lol | 206 | 300 → 280 (6,7 %) | 53 / 96 | 20/20 (8/8 · 6/6 · 6/6) | 20/20 | 0 / 0 | 20 rechazos de ritmo («slow down matey» 17, «too many ephemeral events» 3). NIP-11: 131 072 B por mensaje |
| relay.damus.io | 557 | 300 → 0 (100 %) | — (ráfaga: 280 / 286 con 6 eventos) | 0/20 (0/8 · 0/6 · 0/6) | 0/20 | 0 / 0 | Baneado por ritmo («too many rate-limit violations») en todo el tráfico; la ráfaga aceptó 6 de 20 antes. `VERIFICAR` si la ráfaga provocó el baneo. Verificación final: error de red. NIP-11: 1 000 000 B |
| relay.primal.net | 135 | 300 → 300 (0 %) | 122 / 192 | 20/20 (8/8 · 6/6 · 6/6) | 20/20 | 0 / 0 | Sin rechazos. NIP-11: 1 000 000 B; `max_subscriptions` 20 |
| nostr.mom | NO CONECTA | — | — | — | — | — | Sin conexión en A ni B (2 intentos cada uno) |
| offchain.pub | 427 | 300 → 15 (95 %) | 239 / 279 | 2/20 (0/8 · 0/6 · 2/6) | 2/20 | 0 / 0 | 285 rechazos «Policy violated and pubkey is not in our web of trust»: la clave de la prueba no está en su WoT. Además 5 en la ráfaga y 18 en guardables |
| relay.nostr.net | 149 | 300 → 300 (0 %) | 153 / 895 | 20/20 (8/8 · 6/6 · 6/6) | 20/20 | 0 / 0 | Sin rechazos. Latencia con cola: p95 895 ms, máximo 1 617 ms. NIP-11: `max_limit` 100; 262 144 B |
| relay.nos.social | 341 | 300 → 0 (100 %) | — | 0/20 (0/8 · 0/6 · 0/6) | 0/20 | 0 / 0 | «blocked: kind not allowed» en los 340 eventos: no admite 21777, 4242 ni 30078 |
| relay.snort.social | NO CONECTA | — | — | — | — | — | NIP-11 con HTTP 503; sin conexión en A ni B |
| relay.nostr.band | NO CONECTA | — | — | — | — | — | NIP-11 con timeout; sin conexión en A ni B |
| nostr.wine (de pago, control) | 263 | 300 → 0 (100 %) | — | 0/20 (0/8 · 0/6 · 0/6) | 0/20 | 0 / 0 | «restricted: sign up at nostr.wine» en los 340 eventos (`payment_required`, `restricted_writes`); PoW 0 |
| broker.hivemq.com (WSS) | NO CONECTA | — | — | retained QoS 1: — | — | — | Sin conexión en A ni B (8884) |
| broker.emqx.io (WSS) | NO CONECTA | — | — | retained QoS 1: — | — | — | Sin conexión en A ni B (8084) |
| test.mosquitto.org (WSS) | 333 (B: 345) | 300 → 300 (0 %), QoS 0 | 41 / 61 | retained QoS 1: 10/10 (4/4 · 3/3 · 3/3) | 10/10 retained | 0 / 0 | Sin rechazos. Solo pruebas según sus términos |

Lectura:
- Vivo: en el PC, primal y nostr.net pierden 0 %; nos.lol 6,7 % por límite de ritmo; offchain, damus, nos.social y wine no sirven para el vivo.
- Guardables: 20/20 y persisten en nos.lol, primal y nostr.net; offchain 2/20; damus, nos.social y wine 0/20.
- Cortes: ninguno en los relays conectados durante los 10 min.
- Verificación final (recuperar efímeros tras reconectar): 5 recuperados en nos.lol, primal, nostr.net y offchain; 0 en nos.social y wine. No mide retención: strfry guarda efímeros unos minutos por defecto (`VERIFICAR`).
- Todo lo medido es desde el PC por fibra. Con datos móviles, la latencia y los cortes pueden ser peores (pendiente, H40).

Qué hace el script (para quien lo revise):
- Un solo proceso lanza todos los candidatos a la vez, con un cliente A que publica y uno B que recibe, y un tercero nuevo que consulta al final.
- Los eventos Nostr se firman con BIP-340 propio sobre `node:crypto` (ECDH secp256k1 hace la multiplicación de punto), validado en cada arranque contra los vectores 0 y 1 de `bitcoin/bips`; no hay dependencias ni nada en el scratchpad.
- MQTT 3.1.1 mínimo escrito a mano sobre WSS (CONNECT, SUBSCRIBE, PUBLISH QoS 0 y 1, retained, PINGREQ).
- La latencia es A → relay → B medida en el mismo proceso, y por tanto sin deriva de reloj. Es latencia de cable del PC, no de móvil.
- Es una ráfaga de 20 mensajes a 10/s y después 1 cada 2 s durante `--minutos`; cada minuto, un mensaje regular, uno direccionable y uno retained, de 1, 2 y 4 KB por turnos.
- Los mensajes de prueba (≈ 20 por relay) se quedan guardados para medir la retención; el estado, con una clave desechable, va a `build/relays/` (ignorado por git).

## Recomendación
Decisión según la prueba de 10 min desde el PC del 2026-12-02. Falta confirmarla desde móvil con datos (H40).
- **Protocolo: Nostr para las dos cosas.** Los brokers MQTT públicos no sirven para esto: HiveMQ prohíbe usarlo en apps de las que dependen terceros, y EMQX y Mosquitto son para pruebas. Ni HiveMQ ni EMQX conectaron en la prueba. Mosquitto dio 0 % de pérdida, pero sus términos desaconsejan depender de él. Nostr sirve también para la sincronía, así que basta una pila WebSocket. MQTT queda como plan B de la sesión en vivo si los efímeros de Nostr fallan en el móvil (en el PC no ocurrió).
- **Relays, en este orden:** `wss://relay.primal.net`, `wss://relay.nostr.net`, `wss://nos.lol`.
  - **Sincronía** (direccionable 30078 con etiqueta `d` = id del mensaje, o regular 4242): publicar en los tres. Guardados 20/20 en cada uno tras reconectar. Añadir etiqueta `expiration` (NIP-40) a ~14 días. Al abrir la app se piden los de los últimos días y se republica lo que falte.
  - **Vivo** (efímero 21777): publicar en los dos primeros, que tuvieron 0 % de pérdida. nos.lol queda como tercero por su 6,7 % (límite de ritmo). Con `created_at` tomado de la hora GPS o NTP, no del reloj del móvil. Un solo WebSocket por relay mientras dura la sesión.
  - La lista se cambia en `relays.json` sin publicar versión.
- **Regla de cambio:** la versión anterior de este documento decía «cambiar si pérdidas > 2 %». nos.lol supera ese umbral (6,7 %, todo por límite de ritmo). Se mantiene solo como tercero, y se revisa con la prueba en móvil.
- **Descartados en la prueba:** relay.damus.io (baneo por ritmo; 0/20 guardables), offchain.pub (95 % de pérdida por web of trust), relay.nos.social (no admite los kinds), nostr.wine (de pago), relay.snort.social, relay.nostr.band y nostr.mom (no conectan).
- **Reserva:** vacía. Ningún otro relay cumplió con 20/20 y 0 % de pérdida. Si uno falla, la app sigue con los otros dos.

Bloque final para `relays.json` (archivo estático en `rally-copilot-data`). Vivo usa los dos primeros de la lista:

```json
{
  "v": 1,
  "actualizado": "2026-12-02",
  "protocolo": "nostr",
  "kinds": { "efimero": 21777, "regular": 4242, "direccionable": 30078 },
  "sincronia": ["wss://relay.primal.net", "wss://relay.nostr.net", "wss://nos.lol"],
  "vivo": ["wss://relay.primal.net", "wss://relay.nostr.net", "wss://nos.lol"],
  "reserva": []
}
```

## Consecuencias
- Positivas:
  - Un solo protocolo y una sola dependencia de WebSocket para grupos, sesión en vivo y walkie.
  - Sin cuentas, ni pago, ni términos que prohíban el uso.
  - Los tres relays elegidos anuncian NIP-40 (caducidad) y NIP-09 (borrado) en NIP-11. El borrado no se ha probado.
- Negativas / costes:
  - Los tres relays recomendados corren el mismo software (strfry): una regresión o cambio de política común los afectaría a la vez. La reserva está vacía, así que no hay alternativa medida si fallan los tres.
  - Sin garantía de retención (damus ya borró todo una vez): la app debe republicar y los mensajes viven también en cada móvil.
  - Los operadores ven metadatos: IP, clave pública del autor, etiquetas y ritmo. El contenido va cifrado, pero una etiqueta con el id del grupo lo delata; usar una etiqueta derivada (HMAC del id del grupo con la clave) en vez del id en claro.
  - Los límites de ritmo por IP pueden afectar a móviles detrás del mismo CGNAT.
  - Un relay cualquiera puede empezar a exigir pago, PoW o NIP-42 sin aviso: `relays.json` permite cambiarlos sin publicar versión.
- Seguimiento:
  - Hecho: prueba completa de 10 min y tabla rellenada (2026-12-02).
  - Pendiente (retención): `node scripts/prueba-relays.mjs --verificar build/relays/estado-2d8b1657bf303285.json` a 1 y a 3–5 días; la última vez con `--borrar`.
  - Pendiente: confirmar en el móvil (H40) y revisar si el baneo de damus viene de la ráfaga.
  - Repetirla con un móvil y datos móviles en la Serra (cortes y latencia reales), con una variante de la prueba dentro de la app.
  - Si algún relay falla: documentarlo con datos aquí y preguntar a Joan por un relay propio sin estado (DECISIONES § v2.0).

## ¿Afecta al producto?
No por ahora: los tres relays recomendados cumplen en la prueba desde el PC. Si fallan en el móvil (H40) o en la retención a 1–5 días, sí → entrada en QUESTIONS.md § relay propio sin estado (ya previsto en DECISIONES).

## Fuentes
Consultadas el 2026-12-02. Las marcadas «no oficial» no cuentan como hecho.
- NIP-01 (kinds, OK/CLOSED, prefijos): https://nips.nostr.com/1
- NIP-11 (documento del relay y `limitation`): https://nips.nostr.com/11
- strfry, valores por defecto: https://raw.githubusercontent.com/hoytech/strfry/master/strfry.conf
- relay.damus.io (página del relay: strfry 1.1.0-158, NIPs): https://relay.damus.io
- Damus, borrado de la base: https://damus.io/the-second-nukening/
- nos.lol (página del relay: NIPs, «acepta notas salvo las spam»): https://nos.lol
- relay.primal.net (strfry 1.1.3, NIPs): https://relay.primal.net
- nostr.wine (admisión 18 888 sats): https://nostr.wine
- relay.snort.social (503) y relay.nostr.band (ECONNREFUSED): consultas directas del 2026-12-02
- Mosquitto público (términos, puertos): https://test.mosquitto.org/
- HiveMQ público (términos, puertos): https://www.mqtt-dashboard.com/ y https://www.hivemq.com/mqtt/public-mqtt-broker/
- HiveMQ, política de uso aceptable: https://www.hivemq.com/legal/acceptable-use-policy/
- EMQX público (puertos, advertencia): https://www.emqx.com/en/mqtt/public-mqtt5-broker
- Vectores de prueba de BIP-340: https://raw.githubusercontent.com/bitcoin/bips/master/bip-0340/test-vectors.csv
- No oficial: https://nostrcg.github.io/devguide/relays/overview, https://nostr-relays.com/best-nostr-relays, https://nostr-tools.com/nostr-relays, https://nostr.co.uk/best-nostr-relays-2026/
