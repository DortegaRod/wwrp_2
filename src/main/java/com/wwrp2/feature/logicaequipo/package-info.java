/**
 * Equipos de la partida: los OP los crean, los eliminan y mueven a la gente, y cada jugador elige el
 * suyo libremente entre rondas. De momento con {@code /equipo}; cuando se sepa cuántos equipos hay,
 * será una interfaz de cofre. Estado y decisiones, en el README.md de esta carpeta.
 *
 * <p>Son equipos del scoreboard de Minecraft ({@code wwrp_<nombre>}), así que se guardan con el
 * mundo, siguen de una ronda a otra y otras features los leen con {@code player.getTeam()}.</p>
 *
 * @author Mistic
 */
package com.wwrp2.feature.logicaequipo;
