/**
 * Lógica base de rondas: la máquina de estados central de la partida
 * (espera → preparación → combate → finalización → espera).
 *
 * <p>Los OP la manejan con {@code /ronda iniciar}, {@code /ronda siguiente} y
 * {@code /ronda parar}, y cualquiera puede ver cómo va con {@code /ronda estado}. Al iniciar se
 * puede dar la duración de cada fase, {@code /ronda iniciar 1m 10m 30s} (preparación, combate,
 * finalización; {@code -} para pasar esa fase a mano): aquí solo se guarda, y la feature timer
 * la muestra y pasa de fase. Detrás de las tres duraciones va si se graba, {@code true} o
 * {@code false} ({@code /ronda iniciar - - - false} para no grabar sin tiempos); por defecto se graba.
 * Esta feature no pone reglas en ninguna fase: las demás features escuchan
 * {@link com.wwrp2.feature.rondas.RoundPhaseChangeEvent} para reaccionar a cada fase y usan
 * {@link com.wwrp2.feature.rondas.RoundManager} para consultarla o cambiarla. Por ejemplo, para
 * cerrar el combate cuando solo queda un jugador vivo:</p>
 *
 * <pre>{@code
 * if (RoundManager.phase() == RoundPhase.COMBAT) {
 *     RoundManager.advance(server);
 * }
 * }</pre>
 *
 * @author Mega
 */
package com.wwrp2.feature.rondas;
