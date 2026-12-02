package com.wwrp2.feature.logicaequipo.client;

import com.wwrp2.Wwrp2;
import com.wwrp2.feature.logicaequipo.TeamManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Lista del TAB agrupada por equipos, en lugar de la de Minecraft: cada equipo con su gente debajo y
 * al final los que no tienen. Los equipos y sus colores llegan al cliente con el scoreboard.
 */
@Mod.EventBusSubscriber(modid = Wwrp2.MOD_ID, value = Dist.CLIENT)
public final class TeamTabList {
    private static final ResourceLocation ICONS = new ResourceLocation("textures/gui/icons.png");
    private static final int TOP = 10;
    private static final int ROW_HEIGHT = 9;
    private static final int COLUMN_GAP = 5;
    /** Alto que se deja libre en pantalla (arriba y la barra de objetos). */
    private static final int FREE_HEIGHT = 60;
    /** Sangría de los jugadores: la cara (8) y un hueco antes y después. */
    private static final int NAME_INDENT = 14;
    private static final int PING_WIDTH = 13;

    /** Una fila: un jugador, o la cabecera de un grupo si {@code player} es null. */
    private record Row(Component text, PlayerInfo player) {
    }

    private TeamTabList() {
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_LIST.id())
                || !minecraft.options.keyPlayerList.isDown()) {
            return;
        }
        event.setCanceled(true);
        PlayerTabOverlay vanilla = minecraft.gui.getTabList();
        vanilla.setVisible(true); // Mantiene la narración de Minecraft; al soltar la tecla la apaga él.
        render(event.getGuiGraphics(), minecraft, rows(minecraft, vanilla),
                event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
    }

    private static List<Row> rows(Minecraft minecraft, PlayerTabOverlay vanilla) {
        List<PlayerInfo> remaining = new ArrayList<>(minecraft.player.connection.getListedOnlinePlayers());
        remaining.sort(Comparator.comparing(player -> player.getProfile().getName(), String.CASE_INSENSITIVE_ORDER));
        List<Row> rows = new ArrayList<>();
        for (PlayerTeam team : TeamManager.teams(minecraft.level.getScoreboard())) {
            List<PlayerInfo> members = remaining.stream().filter(player -> player.getTeam() == team).toList();
            addGroup(rows, vanilla, TeamManager.name(team), team.getColor(), members);
            remaining.removeAll(members);
        }
        if (!remaining.isEmpty()) {
            addGroup(rows, vanilla, "Sin equipo", ChatFormatting.GRAY, remaining);
        }
        return rows;
    }

    private static void addGroup(List<Row> rows, PlayerTabOverlay vanilla, String title, ChatFormatting color,
                                 List<PlayerInfo> members) {
        rows.add(new Row(Component.literal("▶ " + title).withStyle(color, ChatFormatting.BOLD), null));
        for (PlayerInfo player : members) {
            rows.add(new Row(vanilla.getNameForDisplay(player), player));
        }
    }

    private static void render(GuiGraphics graphics, Minecraft minecraft, List<Row> rows, int screenWidth, int screenHeight) {
        if (rows.isEmpty()) {
            return;
        }
        Font font = minecraft.font;
        int perColumn = Math.max(1, (screenHeight - FREE_HEIGHT) / ROW_HEIGHT);
        int columns = (rows.size() + perColumn - 1) / perColumn;
        int lines = Math.min(rows.size(), perColumn);
        int columnWidth = 0;
        for (Row row : rows) {
            int extra = row.player() == null ? 0 : NAME_INDENT + PING_WIDTH;
            columnWidth = Math.max(columnWidth, font.width(row.text()) + extra);
        }
        int width = columns * columnWidth + (columns - 1) * COLUMN_GAP;
        int left = (screenWidth - width) / 2;

        graphics.fill(left - 1, TOP - 1, left + width + 1, TOP + lines * ROW_HEIGHT, Integer.MIN_VALUE);
        int rowColor = minecraft.options.getBackgroundColor(0x20FFFFFF);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int x = left + i / perColumn * (columnWidth + COLUMN_GAP);
            int y = TOP + i % perColumn * ROW_HEIGHT;
            graphics.fill(x, y, x + columnWidth, y + 8, rowColor);
            PlayerInfo player = row.player();
            if (player == null) {
                graphics.drawString(font, row.text(), x, y, 0xFFFFFFFF);
                continue;
            }
            PlayerFaceRenderer.draw(graphics, player.getSkinLocation(), x + 4, y, 8);
            boolean spectator = player.getGameMode() == GameType.SPECTATOR;
            graphics.drawString(font, row.text(), x + NAME_INDENT, y, spectator ? 0x90FFFFFF : 0xFFFFFFFF);
            graphics.blit(ICONS, x + columnWidth - 11, y, 0, 176 + pingIcon(player.getLatency()) * 8, 10, 8);
        }
    }

    /** Fila del icono de ping en icons.png, con los mismos tramos que Minecraft. */
    private static int pingIcon(int latency) {
        if (latency < 0) {
            return 5;
        }
        return latency < 150 ? 0 : latency < 300 ? 1 : latency < 600 ? 2 : latency < 1000 ? 3 : 4;
    }
}
