package com.wwrp2.feature.logicaequipo;

import com.wwrp2.feature.rondas.RoundManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Los equipos de la partida, identificados por su nombre sin distinguir mayúsculas. No guarda nada:
 * todo está en el scoreboard. Se usa siempre desde el hilo del servidor.
 */
public final class TeamManager {
    /** Distingue nuestros equipos de los que otros creen con /team. */
    private static final String TEAM_PREFIX = "wwrp_";
    /** Colores de equipo: sin negro, azul oscuro, blanco ni grises, que se leen mal o parecen «sin equipo». */
    private static final List<ChatFormatting> COLORS = List.of(
            ChatFormatting.DARK_GREEN, ChatFormatting.DARK_AQUA, ChatFormatting.DARK_RED, ChatFormatting.DARK_PURPLE,
            ChatFormatting.GOLD, ChatFormatting.BLUE, ChatFormatting.GREEN, ChatFormatting.AQUA, ChatFormatting.RED,
            ChatFormatting.LIGHT_PURPLE, ChatFormatting.YELLOW);

    private TeamManager() {
    }

    /** Los equipos que hay, por orden alfabético. */
    public static List<PlayerTeam> teams(MinecraftServer server) {
        return teams(server.getScoreboard());
    }

    /** Como {@link #teams(MinecraftServer)}, también con el scoreboard del cliente. */
    public static List<PlayerTeam> teams(Scoreboard scoreboard) {
        return scoreboard.getPlayerTeams().stream()
                .filter(team -> team.getName().startsWith(TEAM_PREFIX))
                .sorted(Comparator.comparing(TeamManager::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Nombre de un equipo de {@link #teams}, sin el prefijo interno. */
    public static String name(PlayerTeam team) {
        return team.getName().substring(TEAM_PREFIX.length());
    }

    /** El equipo con ese nombre, o {@code null} si no existe. */
    public static PlayerTeam team(MinecraftServer server, String name) {
        for (PlayerTeam team : teams(server)) {
            if (name(team).equalsIgnoreCase(name)) {
                return team;
            }
        }
        return null;
    }

    /** Crea un equipo vacío, con un color al azar que no tenga otro mientras queden. Devuelve false si ya hay uno con ese nombre. */
    public static boolean create(MinecraftServer server, String name) {
        if (team(server, name) != null) {
            return false;
        }
        List<ChatFormatting> colors = new ArrayList<>(COLORS);
        teams(server).forEach(team -> colors.remove(team.getColor()));
        if (colors.isEmpty()) {
            colors.addAll(COLORS);
        }
        RandomSource random = server.overworld().getRandom();
        PlayerTeam created = server.getScoreboard().addPlayerTeam(TEAM_PREFIX + name);
        created.setDisplayName(Component.literal(name));
        created.setColor(colors.get(random.nextInt(colors.size())));
        return true;
    }

    /** Borra el equipo; sus jugadores se quedan sin equipo. */
    public static void delete(MinecraftServer server, PlayerTeam team) {
        server.getScoreboard().removePlayerTeam(team);
    }

    /** Saca a todos, también a los desconectados, de todos los equipos. Devuelve a cuántos ha sacado. */
    public static int reset(MinecraftServer server) {
        Scoreboard scoreboard = server.getScoreboard();
        int removed = 0;
        for (PlayerTeam team : teams(server)) {
            for (String player : List.copyOf(team.getPlayers())) {
                scoreboard.removePlayerFromTeam(player, team);
                removed++;
            }
        }
        return removed;
    }

    /** Si los jugadores pueden elegir equipo ahora: solo entre rondas. Los OP pueden moverlos siempre. */
    public static boolean canChoose() {
        return !RoundManager.isRoundRunning();
    }

    /** Mete al jugador en el equipo, sacándolo del que tuviera. */
    public static void move(ServerPlayer player, PlayerTeam team) {
        player.server.getScoreboard().addPlayerToTeam(player.getScoreboardName(), team);
    }
}
