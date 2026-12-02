# Feature `logica-equipo`

Responsable: **Mistic** · Rama: `feature/logica-equipo` · Paquete: `com.wwrp2.feature.logicaequipo`

## Qué es

Los equipos (bandos) de la partida. Los OP los crean, los eliminan y mueven a la gente; cada jugador
elige el suyo libremente entre rondas. De momento se maneja con comandos; cuando se sepa cuántos
equipos hay, se elegirá en una interfaz de cofre.

Todo es de servidor: no tiene código de cliente, Mixin ni dependencias nuevas.

## Estado (2026-12-02)

- [x] Comandos `/equipo` y sus líneas en `/wwrp`.
- [x] `./gradlew build` termina bien.
- [x] Probado desde la consola de un servidor dedicado temporal: crear (con espacios y repetido),
  eliminar, `numero`, `reset`, errores y `/wwrp equipo`. Para `reset` se metió un nombre con `/team`.
  También la confirmación (seguidas, con otro comando entre medias y fuera de plazo) y que un equipo
  vacío sigue tras reiniciar el servidor.
- [ ] Probar con jugadores (ver «Cómo probar»).
- [ ] Aprobar, commit y merge en `develop`.
- [ ] Interfaz de cofre (cuando se sepa el número exacto de equipos).

## Comandos

| Comando | Quién | Qué hace |
|---|---|---|
| `/equipo numero` (o `/equipo`) | todos | Cuántos equipos hay, cómo se llaman y quién está en cada uno |
| `/equipo unirse <nombre_equipo>` | todos | Te mete en ese equipo. Solo entre rondas |
| `/equipo crear <nombre_equipo>` | OP | Crea un equipo. No deja repetir nombre |
| `/equipo eliminar <nombre_equipo>` | OP | Elimina el equipo; su gente se queda sin equipo |
| `/equipo mover <jugador> <nombre_equipo>` | OP | Mueve a un jugador conectado (o a varios, con `@a`), también durante la ronda |
| `/equipo reset` | OP | Saca a todos de todos los equipos, también a los desconectados. No elimina los equipos |

OP es permiso 2, como en `/ronda` y `/replay`. Los nombres pueden llevar espacios y no distinguen
mayúsculas.

**Confirmación:** `eliminar` y `reset` hay que escribirlos dos veces seguidas, igual y en menos de 15
segundos. La primera vez solo avisa; otro comando entre medias, o pasarse de tiempo, lo anula.

## Decisiones tomadas

| Tema | Decisión | Por qué |
|---|---|---|
| Dónde se guardan | Equipos del scoreboard de Minecraft (`wwrp_<nombre>`) | Se guardan con el mundo, y killfeed y replay ya leen el scoreboard |
| Cuándo se elige | Solo entre rondas (fase Espera) | Decisión de Mistic. En preparación, combate y finalización solo mueve un OP |
| Al acabar la ronda | Cada uno sigue en su equipo | Decisión de Mistic. Para vaciarlos, `/equipo reset` |
| Cómo se nombran | Por nombre, sin números | Decisión de Mistic: más claro que recordar un número |
| Eliminar y reset | Se confirman escribiendo el comando dos veces seguidas | Decisión de Mistic: evita borrados por error. El plazo de 15 s es para que no valga una primera vez olvidada |
| Renombrar | No hay comando | Decisión de Mistic: se elimina y se crea otro |
| Interfaz | Comandos, por ahora | Falta saber el número de equipos para hacer el cofre |

No está hecho porque no se ha pedido: colores, fuego amigo, salir del equipo por tu cuenta y límite
de gente por equipo.

## Estructura

- `TeamManager`: la lógica (crear, eliminar, mover, vaciar, si se puede elegir). Es lo que usaría la
  interfaz de cofre.
- `TeamCommands`: el comando `/equipo`.
- Fuera del paquete solo cambia `CommandHelp` (sus líneas en `/wwrp`), como pide `CONTRIBUTING.md`.

Otras features ven el equipo de un jugador con `player.getTeam()`.

## Cómo probar

Con `./gradlew runServer` y dos clientes, uno de ellos sin OP:

1. Unirse a un equipo y cambiar a otro entre rondas.
2. Que `/equipo unirse` falle en preparación, combate y finalización.
3. Que el OP pueda mover a otro con `/equipo mover` durante la ronda, y que a ese le llegue el aviso.
4. Que quien no es OP no pueda usar crear, eliminar, mover ni reset, y que no le salgan en `/wwrp`.
5. Que al acabar la ronda cada uno siga en su equipo, y que `/equipo reset`, escrito dos veces,
   los saque a todos.
6. Reiniciar el servidor y que sigan los equipos y su gente.

## Correcciones

Cambios pedidos tras ver la primera versión.

| Fecha | Qué había | Cómo ha quedado |
|---|---|---|
| 2026-12-02 | `/equipo cantidad <n>` creaba o borraba equipos hasta dejar ese número | Sustituido por `/equipo crear` y `/equipo eliminar` con el nombre |
| 2026-12-02 | `/equipo lista` | Ahora es `/equipo numero` |
| 2026-12-02 | `/equipo nombre <n> <nombre>` renombraba un equipo | Quitado: el nombre se pone al crearlo |
| 2026-12-02 | `unirse` y `mover` usaban el número del equipo | Usan su nombre |
| 2026-12-02 | Se podía elegir en espera y en preparación | Solo en espera (entre rondas) |
| 2026-12-02 | No se podía vaciar los equipos | `/equipo reset` |
| 2026-12-02 | `eliminar` y `reset` actuaban a la primera | Hay que escribirlos dos veces seguidas |

## Errores cometidos

Fallos durante el desarrollo, para no repetirlos.

| Fecha | Qué pasó | Cómo se resolvió |
|---|---|---|
| 2026-12-02 | Se supuso que también se elegía en preparación, sin estar decidido | Se preguntó y se corrigió: solo entre rondas |
| 2026-12-02 | Al crear las clases con un script de Bash, falló por las comillas y no escribió nada | Se crearon como ficheros normales |
| 2026-12-02 | La primera prueba en servidor se quedó esperando y hubo que cortarla: la consola de `runServer` lanzada por Gradle no acepta comandos (ya lo decía el README de `replay`) | Se conectó la entrada con un script de inicio de Gradle temporal, fuera del repo (`standardInput = System.in` en `runServer`) |
