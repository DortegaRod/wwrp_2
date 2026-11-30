/**
 * Timer de partida: todo el mundo ve arriba de la pantalla, en una barra de jefe, la fase de la
 * ronda y su tiempo. Si la fase tiene duración ({@code /ronda iniciar 1m 10m 30s}), es una cuenta
 * atrás y al llegar a 0 se pasa sola a la siguiente; si no, se ve lo que lleva y se pasa a mano.
 * Todo es de servidor: la barra de jefe es de Minecraft y no necesita código de cliente.
 *
 * @author Mega
 */
package com.wwrp2.feature.timer;
