package com.wwrp2.feature.timer;

import com.wwrp2.Wwrp2;
import com.wwrp2.feature.rondas.RoundManager;
import com.wwrp2.feature.rondas.RoundPhase;
import com.wwrp2.feature.rondas.RoundPhaseChangeEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Barra de jefe con la fase y el tiempo de la ronda, para todos los jugadores conectados, y paso
 * automático a la fase siguiente cuando se acaba la duración que se puso al iniciar la ronda.
 */
@Mod.EventBusSubscriber(modid = Wwrp2.MOD_ID)
public final class RoundTimer {
    /** Cada cuántos ticks se actualiza la barra (4 veces por segundo, para no mandar paquetes de más). */
    private static final int UPDATE_EVERY_TICKS = 5;

    private static ServerBossEvent bar = newBar();

    private RoundTimer() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!RoundManager.isRoundRunning()) {
            bar.setVisible(false);
            return;
        }
        long duration = RoundManager.phaseDurationTicks();
        long elapsed = RoundManager.ticksInPhase();
        if (duration > 0 && elapsed >= duration) {
            // Aquí no se está repartiendo RoundPhaseChangeEvent, así que se puede cambiar de fase.
            RoundManager.advance(event.getServer());
            return;
        }
        if (elapsed % UPDATE_EVERY_TICKS == 0) {
            update();
        }
    }

    @SubscribeEvent
    public static void onRoundPhase(RoundPhaseChangeEvent event) {
        update();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            bar.addPlayer(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            bar.removePlayer(player);
        }
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        // En un solo jugador el mod sigue cargado al cambiar de mundo: cada servidor con su barra.
        bar.removeAllPlayers();
        bar = newBar();
    }

    private static void update() {
        RoundPhase phase = RoundManager.phase();
        if (phase == RoundPhase.WAITING) {
            bar.setVisible(false);
            return;
        }
        long duration = RoundManager.phaseDurationTicks();
        long elapsed = RoundManager.ticksInPhase();
        long seconds;
        if (duration > 0) {
            // Cuenta atrás redondeando hacia arriba: se ve 0:01 hasta el último tick, no 0:00.
            seconds = (Math.max(0, duration - elapsed) + 19) / 20;
            bar.setProgress(Math.max(0F, Math.min(1F, (float) (duration - elapsed) / duration)));
        } else {
            seconds = elapsed / 20;
            bar.setProgress(1F);
        }
        bar.setName(Component.literal("Ronda " + RoundManager.roundNumber() + " · ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(phase.displayName()).withStyle(phase.color(), ChatFormatting.BOLD))
                .append(Component.literal(" · " + format(seconds) + (duration > 0 ? "" : " (a mano)"))
                        .withStyle(ChatFormatting.WHITE)));
        bar.setColor(color(phase));
        bar.setVisible(true);
    }

    private static String format(long seconds) {
        return seconds >= 3600
                ? String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private static BossEvent.BossBarColor color(RoundPhase phase) {
        return switch (phase) {
            case PREPARATION -> BossEvent.BossBarColor.YELLOW;
            case COMBAT -> BossEvent.BossBarColor.RED;
            case ENDING -> BossEvent.BossBarColor.BLUE;
            case WAITING -> BossEvent.BossBarColor.WHITE;
        };
    }

    private static ServerBossEvent newBar() {
        ServerBossEvent created = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.WHITE,
                BossEvent.BossBarOverlay.PROGRESS);
        created.setVisible(false);
        return created;
    }
}
