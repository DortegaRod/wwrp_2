package com.wwrp2.feature.rondas;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.wwrp2.Wwrp2;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Comando {@code /ronda}. Iniciar, pasar de fase y parar es solo para OP; {@code /ronda} y
 * {@code /ronda estado} los puede usar cualquiera.
 */
@Mod.EventBusSubscriber(modid = Wwrp2.MOD_ID)
public final class RoundCommands {
    /** Nivel de permiso de OP para comandos de juego, el mismo que pide /gamemode. */
    private static final int OP_PERMISSION_LEVEL = 2;
    private static final String PREPARATION_ARG = "preparacion";
    private static final String COMBAT_ARG = "combate";
    private static final String ENDING_ARG = "finalizacion";
    private static final String RECORD_ARG = "grabar";
    /** "1h", "10m", "1m30s"... o solo un número de segundos (grupo 4). */
    private static final Pattern DURATION = Pattern.compile("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?|(\\d+)");

    private RoundCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ronda")
                .executes(RoundCommands::status)
                .then(Commands.literal("estado").executes(RoundCommands::status))
                .then(Commands.literal("iniciar").requires(RoundCommands::isOp).executes(RoundCommands::start)
                        .then(record())
                        .then(Commands.argument(PREPARATION_ARG, StringArgumentType.word()).executes(RoundCommands::start)
                                .then(record())
                                .then(Commands.argument(COMBAT_ARG, StringArgumentType.word()).executes(RoundCommands::start)
                                        .then(record())
                                        .then(Commands.argument(ENDING_ARG, StringArgumentType.word())
                                                .executes(RoundCommands::start)
                                                .then(record())))))
                .then(Commands.literal("siguiente").requires(RoundCommands::isOp).executes(RoundCommands::advance))
                .then(Commands.literal("parar").requires(RoundCommands::isOp).executes(RoundCommands::stop)));
    }

    /**
     * {@code grabar true|false}, que puede ir al final de {@code /ronda iniciar} con o sin
     * duraciones. Es una palabra seguida del valor para que {@code false} no se lea como duración.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> record() {
        return Commands.literal("grabar")
                .then(Commands.argument(RECORD_ARG, BoolArgumentType.bool()).executes(RoundCommands::start));
    }

    /**
     * Pasa "90", "1m30s", "10m" o "1h" a segundos; "-" o "0" es 0 (fase a mano). Devuelve -1 si no
     * se entiende.
     */
    static long parseSeconds(String text) {
        if (text.equals("-")) {
            return 0;
        }
        Matcher matcher = DURATION.matcher(text.toLowerCase(Locale.ROOT));
        if (!matcher.matches() || text.isEmpty()) {
            return -1;
        }
        if (matcher.group(4) != null) {
            return Long.parseLong(matcher.group(4));
        }
        long seconds = 0;
        if (matcher.group(1) != null) {
            seconds += Long.parseLong(matcher.group(1)) * 3600;
        }
        if (matcher.group(2) != null) {
            seconds += Long.parseLong(matcher.group(2)) * 60;
        }
        if (matcher.group(3) != null) {
            seconds += Long.parseLong(matcher.group(3));
        }
        return seconds;
    }

    private static boolean isOp(CommandSourceStack source) {
        return source.hasPermission(OP_PERMISSION_LEVEL);
    }

    private static int start(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Map<RoundPhase, Long> durations = new EnumMap<>(RoundPhase.class);
        String[] args = {PREPARATION_ARG, COMBAT_ARG, ENDING_ARG};
        RoundPhase[] phases = {RoundPhase.PREPARATION, RoundPhase.COMBAT, RoundPhase.ENDING};
        for (int i = 0; i < phases.length; i++) {
            String text;
            try {
                text = StringArgumentType.getString(context, args[i]);
            } catch (IllegalArgumentException missing) {
                break;
            }
            long seconds = parseSeconds(text);
            if (seconds < 0 && (text.equals("true") || text.equals("false"))) {
                source.sendFailure(Component.literal("Para decir si se graba, escribe grabar delante: /ronda iniciar ... grabar "
                        + text));
                return 0;
            }
            if (seconds < 0) {
                source.sendFailure(Component.literal("Duración no válida: \"" + text
                        + "\". Usa segundos (90), minutos y segundos (1m30s) o - para pasar esa fase a mano."));
                return 0;
            }
            durations.put(phases[i], seconds * 20);
        }
        boolean record;
        try {
            record = BoolArgumentType.getBool(context, RECORD_ARG);
        } catch (IllegalArgumentException missing) {
            record = true;
        }
        if (!RoundManager.start(source.getServer(), durations, record)) {
            source.sendFailure(Component.literal("Ya hay una ronda en curso (" + RoundManager.phase().displayName()
                    + "). Usa /ronda siguiente o /ronda parar."));
            return 0;
        }
        return 1;
    }

    private static int advance(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        if (!RoundManager.advance(source.getServer())) {
            source.sendFailure(Component.literal("No hay ninguna ronda en curso. Usa /ronda iniciar."));
            return 0;
        }
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        if (!RoundManager.stop(source.getServer())) {
            source.sendFailure(Component.literal("No hay ninguna ronda en curso."));
            return 0;
        }
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        String text;
        if (RoundManager.isRoundRunning()) {
            long seconds = RoundManager.ticksInPhase() / 20;
            text = String.format("Ronda %d · %s · lleva %d:%02d", RoundManager.roundNumber(),
                    RoundManager.phase().displayName(), seconds / 60, seconds % 60);
            long duration = RoundManager.phaseDurationTicks();
            if (duration > 0) {
                long left = Math.max(0, duration - RoundManager.ticksInPhase() + 19) / 20;
                text += String.format(" · quedan %d:%02d", left / 60, left % 60);
            }
        } else if (RoundManager.roundNumber() == 0) {
            text = "No hay ninguna ronda en curso.";
        } else {
            text = "No hay ninguna ronda en curso. La última fue la ronda " + RoundManager.roundNumber() + ".";
        }
        String message = text;
        context.getSource().sendSuccess(() -> Component.literal(message), false);
        return 1;
    }
}
