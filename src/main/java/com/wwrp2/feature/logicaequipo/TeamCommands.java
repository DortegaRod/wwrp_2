package com.wwrp2.feature.logicaequipo;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.wwrp2.Wwrp2;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Comando {@code /equipo}. Crear, eliminar, vaciar los equipos y mover a otros es solo para OP; ver
 * los equipos y unirse a uno, para cualquiera. Eliminar y vaciar piden confirmación.
 */
@Mod.EventBusSubscriber(modid = Wwrp2.MOD_ID)
public final class TeamCommands {
    /** Nivel de permiso de OP para comandos de juego, el mismo que pide /gamemode. */
    private static final int OP_PERMISSION_LEVEL = 2;
    private static final String TEAM_ARG = "nombre_equipo";
    private static final String PLAYERS_ARG = "jugador";
    private static final long CONFIRM_MILLIS = 15_000;

    /** Comando que espera confirmación de cada uno que lo ha escrito, y hasta cuándo. */
    private record Pending(String input, long deadline) {
    }

    private static final Map<String, Pending> pending = new HashMap<>();

    private TeamCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("equipo")
                .executes(TeamCommands::list)
                .then(Commands.literal("numero").executes(TeamCommands::list))
                .then(Commands.literal("unirse").then(teamArgument().executes(TeamCommands::join)))
                .then(Commands.literal("crear").requires(TeamCommands::isOp)
                        .then(Commands.argument(TEAM_ARG, StringArgumentType.greedyString())
                                .executes(TeamCommands::create)))
                .then(Commands.literal("eliminar").requires(TeamCommands::isOp)
                        .then(teamArgument().executes(TeamCommands::delete)))
                .then(Commands.literal("mover").requires(TeamCommands::isOp)
                        .then(Commands.argument(PLAYERS_ARG, EntityArgument.players())
                                .then(teamArgument().executes(TeamCommands::move))))
                .then(Commands.literal("reset").requires(TeamCommands::isOp).executes(TeamCommands::reset)));
    }

    /** Cualquier otro comando entre medias anula la confirmación: tienen que ser dos veces seguidas. */
    @SubscribeEvent
    public static void onCommand(CommandEvent event) {
        String input = event.getParseResults().getReader().getString();
        pending.computeIfPresent(event.getParseResults().getContext().getSource().getTextName(),
                (name, waiting) -> waiting.input().equals(input) ? waiting : null);
    }

    /** True si es la segunda vez seguida que escribe este comando; si no, avisa de lo que va a pasar y espera a la segunda. */
    private static boolean confirmed(CommandContext<CommandSourceStack> context, String warning) {
        CommandSourceStack source = context.getSource();
        String input = context.getInput();
        long now = Util.getMillis();
        Pending waiting = pending.remove(source.getTextName());
        if (waiting != null && waiting.input().equals(input) && now <= waiting.deadline()) {
            return true;
        }
        pending.put(source.getTextName(), new Pending(input, now + CONFIRM_MILLIS));
        source.sendSuccess(() -> Component.literal(warning + " Escribe el mismo comando otra vez antes de "
                + CONFIRM_MILLIS / 1000 + " segundos para confirmar.").withStyle(ChatFormatting.YELLOW), false);
        return false;
    }

    private static boolean isOp(CommandSourceStack source) {
        return source.hasPermission(OP_PERMISSION_LEVEL);
    }

    /** Nombre de un equipo existente. Admite espacios, así que tiene que ser el último argumento. */
    private static RequiredArgumentBuilder<CommandSourceStack, String> teamArgument() {
        return Commands.argument(TEAM_ARG, StringArgumentType.greedyString())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        TeamManager.teams(context.getSource().getServer()).stream().map(TeamManager::name), builder));
    }

    private static String teamName(CommandContext<CommandSourceStack> context) {
        return StringArgumentType.getString(context, TEAM_ARG).strip();
    }

    /** El equipo del argumento; si no existe, avisa y devuelve {@code null}. */
    private static PlayerTeam team(CommandContext<CommandSourceStack> context) {
        String name = teamName(context);
        PlayerTeam team = TeamManager.team(context.getSource().getServer(), name);
        if (team == null) {
            context.getSource().sendFailure(Component.literal(
                    "No existe el equipo " + name + ". Mira los que hay con /equipo numero."));
        }
        return team;
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        List<PlayerTeam> teams = TeamManager.teams(context.getSource().getServer());
        MutableComponent message = Component.literal("Equipos: " + teams.size()).withStyle(ChatFormatting.GOLD);
        for (PlayerTeam team : teams) {
            Collection<String> players = team.getPlayers();
            message.append(Component.literal("\n" + TeamManager.name(team)).withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal(" (" + players.size() + ") " + String.join(", ", players))
                            .withStyle(ChatFormatting.GRAY));
        }
        context.getSource().sendSuccess(() -> message, false);
        return teams.size();
    }

    private static int join(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        if (!TeamManager.canChoose()) {
            context.getSource().sendFailure(Component.literal(
                    "Solo se puede elegir equipo entre rondas. Durante la ronda, pídeselo a un OP."));
            return 0;
        }
        PlayerTeam team = team(context);
        if (team == null) {
            return 0;
        }
        TeamManager.move(player, team);
        context.getSource().sendSuccess(() -> Component.literal("Te has unido a " + TeamManager.name(team)), false);
        return 1;
    }

    private static int create(CommandContext<CommandSourceStack> context) {
        String name = teamName(context);
        if (name.isEmpty()) {
            context.getSource().sendFailure(Component.literal("El equipo necesita un nombre."));
            return 0;
        }
        if (!TeamManager.create(context.getSource().getServer(), name)) {
            context.getSource().sendFailure(Component.literal("Ya existe el equipo " + name + "."));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("Equipo creado: " + name), true);
        return 1;
    }

    private static int delete(CommandContext<CommandSourceStack> context) {
        PlayerTeam team = team(context);
        if (team == null) {
            return 0;
        }
        String name = TeamManager.name(team);
        if (!confirmed(context, "Se va a eliminar el equipo " + name + " (jugadores: " + team.getPlayers().size() + ").")) {
            return 0;
        }
        TeamManager.delete(context.getSource().getServer(), team);
        context.getSource().sendSuccess(() -> Component.literal("Equipo eliminado: " + name), true);
        return 1;
    }

    private static int move(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, PLAYERS_ARG);
        PlayerTeam team = team(context);
        if (team == null) {
            return 0;
        }
        for (ServerPlayer player : players) {
            TeamManager.move(player, team);
            player.sendSystemMessage(Component.literal("Te han movido a " + TeamManager.name(team)));
        }
        context.getSource().sendSuccess(() -> Component.literal(
                "Jugadores movidos a " + TeamManager.name(team) + ": " + players.size()), true);
        return players.size();
    }

    private static int reset(CommandContext<CommandSourceStack> context) {
        if (!confirmed(context, "Se va a sacar a todos de todos los equipos.")) {
            return 0;
        }
        int removed = TeamManager.reset(context.getSource().getServer());
        context.getSource().sendSuccess(() -> Component.literal("Jugadores sacados de su equipo: " + removed), true);
        return removed;
    }
}
