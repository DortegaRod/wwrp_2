package com.wwrp2.feature.replay;

import com.mojang.logging.LogUtils;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.wwrp2.Wwrp2;
import com.wwrp2.feature.rondas.RoundCommands;
import com.wwrp2.feature.rondas.RoundPhase;
import com.wwrp2.feature.rondas.RoundPhaseChangeEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Fase 2: graba cada ronda sola. Empieza al pasar a Preparación y para cuando la ronda termina
 * (jugada entera o cortada con {@code /ronda parar}). El archivo se llama
 * {@code ronda-<N>_<fecha>.mcpr}. Cada cambio de fase deja un marcador ({@code Ronda 2: Combate}).
 *
 * <p>La grabación de la ronda manda: si al empezar la ronda había una grabación manual de zona,
 * se para (se guarda) y empieza la de la ronda. Si durante la ronda un admin hace
 * {@code /replay stop}, se respeta y al terminar la ronda no se hace nada.</p>
 *
 * <p>{@code /ronda iniciar [duraciones] --no-replay} empieza la ronda sin grabarla (para pruebas).</p>
 */
@Mod.EventBusSubscriber(modid = Wwrp2.MOD_ID)
public final class ReplayRounds {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** La grabación que arrancó la ronda en curso, para no parar al terminar una que sea manual. */
    private static ZoneRecorder roundRecording;

    /** La siguiente ronda que empiece no se graba (puesto por {@code /ronda iniciar --no-replay}). */
    private static boolean skipNextRound;

    private ReplayRounds() {
    }

    /**
     * Cuelga {@code --no-replay} al final de {@code /ronda iniciar [preparación] [combate]
     * [finalización]}. Brigadier junta estos nodos con los de {@link RoundCommands} porque se llaman
     * igual, así la feature de rondas no tiene que saber nada del replay; las duraciones las sigue
     * leyendo {@link RoundCommands#start}. El permiso se repite en {@code iniciar} porque Brigadier
     * se queda con el del primer registro.
     */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ronda")
                .then(Commands.literal("iniciar").requires(source -> source.hasPermission(2))
                        .then(noReplay())
                        .then(Commands.argument("preparacion", StringArgumentType.word()).then(noReplay())
                                .then(Commands.argument("combate", StringArgumentType.word()).then(noReplay())
                                        .then(Commands.argument("finalizacion", StringArgumentType.word())
                                                .then(noReplay()))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> noReplay() {
        return Commands.literal("--no-replay").executes(ReplayRounds::startWithoutReplay);
    }

    private static int startWithoutReplay(CommandContext<CommandSourceStack> context) {
        skipNextRound = true;
        int result = RoundCommands.start(context);
        skipNextRound = false; // Si la ronda no llegó a empezar, que no se quede para la siguiente.
        return result;
    }

    @SubscribeEvent
    public static void onRoundPhaseChange(RoundPhaseChangeEvent event) {
        MinecraftServer server = event.getServer();
        int round = event.getRoundNumber();
        if (event.getRoundPhase() == RoundPhase.PREPARATION) {
            startRound(server, round);
        }
        // Marcador de fase en la grabación que haya (de la ronda o manual), antes de pararla.
        ZoneRecorder recording = ZoneRecorder.active();
        if (recording != null) {
            recording.addMarker(MarkerType.FASE, "Ronda " + round + ": " + (event.isRoundOver()
                    ? (event.wasStopped() ? "cancelada" : "terminada")
                    : event.getRoundPhase().displayName()));
        }
        if (event.isRoundOver()) {
            stopRound(server, round, event.wasStopped());
        }
    }

    private static void startRound(MinecraftServer server, int round) {
        // Los replays solo se ven fuera de ronda: quien esté viendo uno vuelve al mundo.
        ReplayViewer.stopAll(Component.literal("Empieza la ronda " + round + ": has vuelto del replay.")
                .withStyle(ChatFormatting.YELLOW));
        if (skipNextRound) {
            roundRecording = null;
            tellAdmins(server, "Replay: la ronda " + round + " NO se graba (--no-replay).", ChatFormatting.YELLOW);
            return;
        }
        ReplayRecorder manual = ZoneRecorder.stop();
        if (manual != null) {
            tellAdmins(server, "Replay: paro la grabación manual (" + manual.getOutput().getFileName()
                    + ") para grabar la ronda " + round + ".", ChatFormatting.YELLOW);
        }
        String error = ZoneRecorder.start(server, "ronda-" + round + "_" + ReplayManager.stamp());
        if (error != null) {
            roundRecording = null;
            LOGGER.warn("Replay: no se pudo grabar la ronda {}: {}", round, error);
            tellAdmins(server, "Replay: la ronda " + round + " NO se está grabando. " + error, ChatFormatting.RED);
            return;
        }
        roundRecording = ZoneRecorder.active();
        tellAdmins(server, "Replay: grabando la ronda " + round + ".", ChatFormatting.GRAY);
    }

    private static void stopRound(MinecraftServer server, int round, boolean cancelled) {
        ZoneRecorder recording = roundRecording;
        roundRecording = null;
        if (recording == null || ZoneRecorder.active() != recording) {
            return; // No se grababa, o un admin la paró o la cambió por una manual.
        }
        ReplayRecorder recorder = ZoneRecorder.stop();
        if (recorder != null) {
            tellAdmins(server, "Replay: ronda " + round + (cancelled ? " (cancelada)" : "")
                    + " guardándose en " + recorder.getOutput().getFileName() + ".", ChatFormatting.GRAY);
        }
    }

    /** Los avisos solo los ven los OP (permiso 2), igual que los comandos {@code /replay}. */
    private static void tellAdmins(MinecraftServer server, String text, ChatFormatting color) {
        Component message = Component.literal(text).withStyle(color);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.hasPermissions(2)) {
                player.sendSystemMessage(message);
            }
        }
    }
}
