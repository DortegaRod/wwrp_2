package com.wwrp2.feature.rondas;

import com.wwrp2.Wwrp2;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumMap;
import java.util.Map;

/**
 * Máquina de estados de la ronda: guarda la fase actual, el número de ronda y cuánto lleva la
 * fase, anuncia cada cambio en el chat y lanza {@link RoundPhaseChangeEvent}.
 *
 * <p>Solo existe en el servidor y no se guarda en el mundo: al arrancar el servidor siempre se
 * empieza en {@link RoundPhase#WAITING}. Se usa siempre desde el hilo del servidor (comandos,
 * eventos del juego, ticks).</p>
 */
@Mod.EventBusSubscriber(modid = Wwrp2.MOD_ID)
public final class RoundManager {
    private static RoundPhase phase = RoundPhase.WAITING;
    private static int roundNumber;
    private static long ticksInPhase;
    private static boolean changingPhase;
    /** Duración en ticks de cada fase de la ronda en curso; las que no están se pasan a mano. */
    private static final Map<RoundPhase, Long> durations = new EnumMap<>(RoundPhase.class);
    /** Si la ronda en curso se graba; lo lee la feature replay al empezar la ronda. */
    private static boolean recorded = true;

    private RoundManager() {
    }

    public static RoundPhase phase() {
        return phase;
    }

    /** Número de la ronda en curso, o de la última que se jugó; 0 si todavía no ha habido ninguna. */
    public static int roundNumber() {
        return roundNumber;
    }

    /** Ticks que lleva la fase actual (20 ticks = 1 segundo). Lo usa la feature timer. */
    public static long ticksInPhase() {
        return ticksInPhase;
    }

    public static boolean isRoundRunning() {
        return phase != RoundPhase.WAITING;
    }

    /**
     * Cuánto dura la fase actual en ticks, según lo que se puso al iniciar la ronda; 0 si no tiene
     * duración y se pasa a mano. La feature timer la muestra y pasa de fase cuando se acaba.
     */
    public static long phaseDurationTicks() {
        return durations.getOrDefault(phase, 0L);
    }

    /**
     * Si la ronda en curso (o la que está empezando) se graba: es lo que se puso en
     * el último {@code true|false} de {@code /ronda iniciar}, y por defecto sí. Lo lee la feature replay.
     */
    public static boolean isRecorded() {
        return recorded;
    }

    /** Empieza una ronda nueva en preparación, con todas las fases a mano. Devuelve false si ya hay una en curso. */
    public static boolean start(MinecraftServer server) {
        return start(server, Map.of(), true);
    }

    /**
     * Empieza una ronda nueva en preparación, con la duración en ticks de cada fase que la tenga
     * (las que no estén se pasan a mano). Devuelve false si ya hay una en curso.
     */
    public static boolean start(MinecraftServer server, Map<RoundPhase, Long> phaseDurations) {
        return start(server, phaseDurations, true);
    }

    /** Como {@link #start(MinecraftServer, Map)}, diciendo además si la ronda se graba. */
    public static boolean start(MinecraftServer server, Map<RoundPhase, Long> phaseDurations, boolean record) {
        checkNotChangingPhase();
        if (isRoundRunning()) {
            return false;
        }
        recorded = record;
        durations.clear();
        phaseDurations.forEach((p, ticks) -> {
            if (ticks > 0) {
                durations.put(p, ticks);
            }
        });
        roundNumber++;
        changePhase(server, RoundPhase.PREPARATION, false);
        return true;
    }

    /**
     * Pasa a la fase siguiente; desde finalización la ronda termina y se vuelve a espera.
     * Devuelve false si no hay ronda en curso.
     */
    public static boolean advance(MinecraftServer server) {
        checkNotChangingPhase();
        if (!isRoundRunning()) {
            return false;
        }
        changePhase(server, phase.next(), false);
        return true;
    }

    /** Corta la ronda en curso y vuelve a espera. Devuelve false si no hay ronda en curso. */
    public static boolean stop(MinecraftServer server) {
        checkNotChangingPhase();
        if (!isRoundRunning()) {
            return false;
        }
        changePhase(server, RoundPhase.WAITING, true);
        return true;
    }

    private static void checkNotChangingPhase() {
        // Un cambio de fase dentro de otro haría que cada feature viera las fases en distinto orden.
        if (changingPhase) {
            throw new IllegalStateException(
                    "No se puede cambiar de fase mientras se reparte RoundPhaseChangeEvent; hazlo en el siguiente tick");
        }
    }

    private static void changePhase(MinecraftServer server, RoundPhase next, boolean stopped) {
        RoundPhase previous = phase;
        phase = next;
        if (next == RoundPhase.WAITING) {
            durations.clear();
        }
        ticksInPhase = 0;

        server.getPlayerList().broadcastSystemMessage(announcement(next, stopped), false);

        changingPhase = true;
        try {
            MinecraftForge.EVENT_BUS.post(new RoundPhaseChangeEvent(server, previous, next, roundNumber, stopped));
        } finally {
            changingPhase = false;
        }
    }

    private static Component announcement(RoundPhase next, boolean stopped) {
        MutableComponent message = Component.literal("[Ronda " + roundNumber + "] ").withStyle(ChatFormatting.GOLD);
        if (next == RoundPhase.WAITING) {
            String end = stopped ? "Ronda cancelada" : "Ronda terminada";
            return message.append(Component.literal(end).withStyle(ChatFormatting.GRAY));
        }
        return message.append(Component.literal(next.displayName()).withStyle(next.color(), ChatFormatting.BOLD));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ticksInPhase++;
        }
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        // En un solo jugador el mod sigue cargado al cambiar de mundo: cada servidor empieza de cero.
        phase = RoundPhase.WAITING;
        roundNumber = 0;
        durations.clear();
        recorded = true;
        ticksInPhase = 0;
        changingPhase = false;
    }
}
