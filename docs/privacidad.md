# Política de privacidad de Rally Copilot

> Propósito: política de privacidad pública de la app (enlazada desde Google Play) · Audiencia: usuarios de la app · Actualizado: 2026-12-06 · Relacionado: [play.md](play.md), [DECISIONES.md](DECISIONES.md)

## Resumen
Rally Copilot no tiene cuentas, ni anuncios, ni analítica, ni servidores propios. Por defecto, tu posición, tus
recorridos y tus tiempos se quedan en tu móvil: la app no los envía a nadie.

Desde la versión 2.0 puedes crear o unirte a **grupos privados de amigos**. Solo si lo haces, la app envía, cifrado con
la clave del grupo, lo siguiente a los demás miembros: tus mejores tiempos por tramo (sin coordenadas), y, mientras dure
una **sesión en vivo** que tú inicies o aceptes, tu posición y tus notas de voz. No hay servidor nuestro: los mensajes
pasan por relays públicos de terceros que ven tu dirección IP y cuándo envías, pero no el contenido. Lo que un móvil
envía a otros **no se puede borrar de los móviles que ya lo recibieron**.

Internet también se usa para descargar mapas y refrescar incidencias de tráfico; esas peticiones no llevan tu posición
ni datos tuyos (ver «Red»).

## Qué sale del móvil y con quién
Sin grupos, solo salen las peticiones de «Red». Con grupos:

| Dato | Cuándo | Quién lo ve | Cómo viaja |
|---|---|---|---|
| Seudónimo y color (los eliges tú) y tu identificador de autor (huella de tu clave pública) | Al unirte a un grupo | Los miembros del grupo | Cifrado con la clave del grupo |
| Tiempo total y curva distancia-tiempo de tu mejor pasada por cada celda de carretera, con la fecha del día y el identificador de la celda (incluye la carretera y el trozo) | Automáticamente, en los grupos a los que perteneces: al acabar un tramo con récord y al abrir la app | Los miembros del grupo | Cifrado; **sin coordenadas** |
| Tu posición (precisa), rumbo y velocidad | Solo mientras una sesión en vivo está activa | Los coches de esa sesión (2–4) | Cifrado de extremo a extremo; mensajes efímeros |
| La ruta guiada, si eres el líder de la sesión (simplificada) | Solo mientras la sesión está activa y tú llevas una ruta | Los coches de esa sesión, que la siguen o se dirigen hacia tu coche | Cifrado de extremo a extremo; mensajes efímeros |
| Notas de voz cortas (walkie, hasta 10 s) | Solo dentro de una sesión en vivo, cuando tú pulsas | Los coches de esa sesión | Cifrado de extremo a extremo; mensajes efímeros |
| La invitación (identificador del grupo y su clave) | Cuando tú la compartes por QR, enlace o archivo | Quien reciba el QR, el enlace o el archivo | Ver «Invitaciones» |

Los demás datos (recorridos completos, trazas, notas editadas, ajustes) no salen del móvil.

## Qué guarda la app y dónde
- **Ubicación precisa:** se usa para guiarte, generar las notas de rally, medir los tramos y mostrarte en el mapa.
  Se procesa en el móvil. Solo sale de él durante una sesión en vivo, como se explica arriba.
- **Recorridos, tramos, tiempos, notas editadas y ajustes:** se guardan en una base de datos local del móvil. La app
  tiene desactivada la copia de seguridad de Android (`allowBackup`): esa copia no guarda nada de Rally Copilot.
- **Grupos:** tu identidad, las claves de tus grupos, los miembros y los tiempos recibidos se guardan en la base de datos
  local. Lo recibido de otros miembros se queda en tu móvil aunque ellos salgan del grupo.
- **Copia de seguridad propia:** solo sale del almacenamiento privado de la app si tú la exportas (Ajustes > Datos) o si
  compartes un tramo en GPX con el menú de Android. Eres tú quien elige el destino. Ver el aviso de la copia más abajo.
- **Registros de diagnóstico y copia automática:** la app puede dejar un registro de diagnóstico y una copia
  automática de tus datos en su carpeta externa, accesible por USB. Se controla con un interruptor en Ajustes > Datos.
  No se envían a ningún sitio: solo los lee quien conecte el móvil por USB. El registro de diagnóstico filtra las
  coordenadas antes de escribir (guarda velocidades, precisiones, distancias, tiempos y nombres de vía). La copia
  automática sí contiene tus recorridos, igual que la copia que exportas a mano, y también tu identidad y las claves de tus grupos.

## Grupos de amigos
- **Qué es:** un grupo tiene un identificador y una clave secreta. Quien tiene la clave es miembro y puede leer todo lo
  del grupo. No hay grupos públicos, ni buscador de grupos, ni clasificación global: solo se entra con invitación.
- **Qué ven los miembros:** tu seudónimo y color, tus mejores tiempos por celda con la fecha del día, y por tanto **qué
  carreteras has hecho y qué día**. No ven coordenadas ni tus recorridos. Ni el seudónimo ni la identidad se comprueban:
  cualquiera puede elegir el nombre que quiera.
- **Sesión en vivo:** la inicia un miembro desde el grupo o desde el botón del mapa («Salir juntos», también en
  marcha) y acaba con «Terminar» o 20 segundos después de acabar la conducción. Si quien la creó pulsa «Terminar» y
  quedan al menos dos coches más, la salida sigue y el liderazgo pasa al siguiente de la fila; con menos, acaba para todos.
  Mientras está activa, tu móvil envía tu posición cada pocos segundos a los coches de la sesión, también con la
  pantalla apagada, y el líder envía además su ruta si la lleva. Si no hay cobertura, los demás ven una posición
  estimada y atenuada que a los ~60 segundos queda fija con «hace N s». **Esta es la única función que comparte tu
  posición, y solo con los coches de la sesión.** Nada de esto se envía fuera de una sesión, y las pasadas que se
  comparten con el grupo nunca llevan coordenadas.
- **Notas de voz (walkie):** se graban en el móvil, se cifran y se envían solo dentro de la sesión. Suenan en el móvil de
  los demás en cuanto calla el copiloto. La app no guarda tu voz después de enviarla; las notas recibidas no se
  conservan tras reproducirse (VERIFICAR contra el código antes de publicar).
- **Cifrado:** todo lo que sale del móvil hacia un grupo va cifrado con AES-256-GCM, con claves derivadas de la clave del
  grupo; las pasadas llevan además tu firma. Es cifrado de extremo a extremo entre los miembros: ni los relays ni nosotros
  podemos leerlo. Límites: la clave de un grupo es fija, así que quien haya estado en él conserva la clave y podría
  leer lo que capture después; y no hay moderación central. La app ofrece dos herramientas: **Bloquear** a un miembro
  (solo en tu móvil: ocultas su clasificación, su actividad, su coche en la sesión y su radio; no se publica ni lo ve nadie) y **Regenerar
  invitación** (crea un grupo nuevo, con clave nueva, para los miembros que elijas, que es la forma de echar a alguien).
- **Invitaciones:** la invitación (id y clave) va en un QR, un enlace `https://trombonet12.github.io/Rally-Copilot/unirse/#…`
  o un archivo `.rcgrupo`. En el enlace, la invitación está en el fragmento (lo que sigue a `#`), que el navegador no envía
  a ningún servidor; la página de GitHub Pages solo ve que alguien la ha visitado (dirección IP). **Pero si pegas el
  enlace en un chat, el servicio de mensajería y quien lea ese chat tienen la clave.** Compártela solo con quien quieras
  dentro del grupo.
- **Terceros que transportan los mensajes:** a distancia, los mensajes pasan por relays públicos del protocolo Nostr:
  `relay.primal.net`, `relay.nostr.net` y `nos.lol`. Son servidores de terceros, fuera de nuestro control y con sus
  propias políticas. Ven tu dirección IP, cuándo y con qué ritmo envías, el tamaño de los mensajes y una clave
  pública de Nostr propia de cada grupo (no tu identidad); las etiquetas del grupo van derivadas, no en claro. No ven el
  contenido. Los mensajes de los récords llevan una fecha de caducidad de 30 días y los móviles los republican a los 15, pero
  cada relay hace lo que quiere: puede guardarlos más tiempo, perderlos o rechazarlos. Los mensajes efímeros de la sesión
  en vivo no deberían guardarse, aunque algún relay puede conservarlos unos minutos.
- **Sin internet:** juntos, los miembros pueden sincronizar con un archivo (menú de Android), con QR o por la Wi-Fi local.
  La Wi-Fi local solo se activa mientras tienes abierta la pantalla de un grupo: la app se anuncia en esa red con un
  servicio `_rallycopilot._tcp`, así que los demás dispositivos de la red pueden ver que hay un móvil con la app, pero no
  el contenido, que va cifrado.
- **Lo enviado no se puede borrar:** cada miembro guarda lo que recibe y no hay forma de ordenar a su móvil que lo borre.
  Tampoco en los relays, más allá de su caducidad.

## Copia de seguridad e identidad: aviso
Tu identidad de grupo es una clave que se guarda en el móvil, protegida por el almacén de claves de Android. Para que no
la pierdas al cambiar de móvil, **la copia de seguridad (exportada y la automática de la carpeta de la app) incluye tu
identidad y las claves de todos tus grupos sin cifrar**. Es una decisión consciente y el riesgo está aceptado: la carpeta
solo es accesible por USB o con el móvil desbloqueado. Pero quien consiga esa copia puede hacerse pasar por ti y leer los
mensajes de tus grupos. Guárdala en un sitio privado, no la compartas, y si se filtra, sal de esos grupos y crea otros
nuevos. Sin copia, si pierdes el móvil o desinstalas, pierdes la identidad y se crea otra nueva: los tiempos que ya
enviaste siguen en los demás móviles con la identidad antigua.

## Permisos
- **Ubicación (precisa y aproximada):** solo con la app en uso, incluso con la pantalla apagada mientras guía,
  cronometra un tramo o comparte posición en una sesión en vivo. La app no pide ubicación en segundo plano. Mientras dura,
  el sistema muestra una notificación permanente.
- **Micrófono:** se usa en dos casos. (1) Si activas «Copiloto» o pulsas el micrófono para dar una orden: el
  reconocimiento de voz se hace en el propio móvil, sin conexión (Vosk), y no se guarda audio ni transcripciones. (2) Dentro
  de una sesión en vivo, mientras mantienes pulsado el botón del walkie (o con «Copiloto, radio»): se graba una nota de hasta 10 s
  que se cifra y se envía a los coches de la sesión.
- **Cámara:** solo para leer el QR de invitación a un grupo; se pide al tocar «Escanear». La imagen se analiza en el móvil
  y no se guarda ni se envía.
- **Red local y dispositivos Wi-Fi cercanos:** solo para sincronizar un grupo por Wi-Fi local sin internet (anuncio y
  descubrimiento en la red). Se declara sin usarse para deducir tu posición.
- **Bluetooth (conexión):** solo para enviar la voz del copiloto al intercomunicador del casco y escuchar tus órdenes por
  él. Si lo deniegas, todo sigue por el altavoz y el micrófono del móvil.
- **Notificaciones y servicio en primer plano:** avisan de la navegación en marcha, de las descargas de mapas, de la
  escucha de «Copiloto» y de la sesión en vivo.
- **Internet y estado de la red:** para las conexiones descritas en «Red».

## Red
La app funciona sin conexión. Solo se conecta en estos casos:
- **Datos de mapas:** se descargan de GitHub, del repositorio público `rally-copilot-data`: mapas, vías, radares, índice
  de búsqueda y relieve, por comunidades autónomas (Mallorca y las regiones de España que elijas) y, si lo pides,
  satélite.
- **Incidencias de tráfico:** se consultan al Punto de Acceso Nacional (NAP) de la DGT al abrir la app, al iniciar una
  ruta y cada 10 minutos mientras conduces. Con las regiones de Cataluña y País Vasco instaladas, también se piden las
  incidencias del Servei Català de Trànsit y de Trafikoa, a través del mismo NAP.
- **Mapa de satélite:** cuando usas esa capa y no tienes la zona descargada, la app pide teselas de las ortofotos PNOA
  al servidor del Instituto Geográfico Nacional (IGN). El servidor ve qué zona del mapa se pide y tu dirección IP.
- **Enlaces cortos de mapas:** si pegas un enlace corto, la app lo sigue por internet para obtener las coordenadas.
- **Grupos:** relays públicos de Nostr, solo si perteneces a un grupo (ver «Grupos de amigos»). Una lista de relays
  actualizable se lee del repositorio de datos.
- **Invitaciones:** al abrir el enlace de invitación, tu navegador carga una página estática de GitHub Pages.

Salvo la zona de las teselas de satélite y el contenido cifrado de los grupos, estas peticiones no incluyen tu ubicación
ni ningún identificador de la app. Como en cualquier conexión a internet, los servidores ven tu dirección IP. Las rutas
se calculan en el móvil.

## Terceros
Sin publicidad, sin analítica, sin cuentas y sin servidores propios. Los servicios con los que se conecta la app son
GitHub (datos de mapas y página de invitación), la DGT con su NAP (incidencias, también las de Cataluña y País Vasco), el
IGN (satélite) y, solo si usas grupos, los relays públicos `relay.primal.net`, `relay.nostr.net` y `nos.lol`. Se rigen por
sus propias políticas; no controlamos qué guardan ni durante cuánto tiempo. Si instalas la app desde Google Play,
Play gestiona la descarga y las actualizaciones.

## Tus derechos y cómo dejar de compartir
- **Sin grupos, no hay nada que pedirnos:** no tenemos servidor ni cuentas, así que no tenemos tus datos. Los datos
  locales se borran al desinstalar la app.
- **Dejar de compartir:** sal del grupo desde su pantalla (tu móvil deja de enviar y recibir en él); termina la sesión en
  vivo con «Terminar»; o revoca los permisos de ubicación, micrófono, cámara y red local en los ajustes de Android.
  La posición solo se comparte durante una sesión activa.
- **Lo ya enviado:** no podemos borrarlo de los móviles de los demás miembros ni de los relays. Puedes pedirles que
  lo borren. Los mensajes de los relays caducan solos a los 30 días como mucho si el relay respeta la caducidad.
- **Corregir tus datos:** el seudónimo y el color se cambian en la app; los tiempos de otros miembros no los puedes
  modificar. Un tiempo ya enviado no se retira.
- **Acceso y portabilidad:** exporta la copia desde Ajustes > Datos, que es un archivo con tus datos locales.
- **Consentimiento y edad:** compartir con un grupo es opcional y empieza con tu acción (crear o unirte). La app es solo
  para mayores de 18 años.
- **Reclamaciones:** si estás en la UE, puedes reclamar ante la Agencia Española de Protección de Datos
  (https://www.aepd.es).

## Contacto
Trombonet12© and Co. Interactive Systems Solutions · trombonet12@trombonet12.es · https://www.trombonet12.es/
