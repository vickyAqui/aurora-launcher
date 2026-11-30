package com.aurorasounds.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.client.event.RenderGuiEvent;

/** Painel de times estilo servidor de minigames, lido do scoreboard vanilla. */
public final class ScoreboardHud {
    private static final String KILLS_OBJECTIVE = "aurora_kills";
    private static final String ELIMS_OBJECTIVE = "aurora_elims";
    private static final List<String> ORDER = List.of("azul", "verde", "amarelo", "vermelho");

    private static final int PANEL_BG = 0xDD202029;
    private static final int PANEL_BORDER = 0xFF8A6A3A;
    private static final int TITLE_BG = 0xFF8E2E2E;
    private static final int TITLE_BG_INNER = 0xFFBC4A32;
    private static final int TITLE_TEXT = 0xFFFFD86B;
    private static final int HEADER_TEXT = 0xFFA8A8B4;
    private static final int VALUE_TEXT = 0xFFFFFFFF;

    private ScoreboardHud() {
    }

    public static void render(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        Scoreboard board = mc.level.getScoreboard();
        Objective kills = board.getObjective(KILLS_OBJECTIVE);
        if (kills == null) return;

        Objective elims = board.getObjective(ELIMS_OBJECTIVE);
        Map<String, Integer> killMap = readScores(board, kills);
        Map<String, Integer> elimMap = elims == null ? Map.of() : readScores(board, elims);
        List<Row> rows = buildRows(board, killMap, elimMap);
        if (rows.isEmpty()) return;

        int width = 188;
        int rowHeight = 18;
        int titleHeight = 19;
        int headerHeight = 14;
        int height = titleHeight + headerHeight + rows.size() * rowHeight + 6;
        int x = event.getWindow().getGuiScaledWidth() - width - 8;
        int y = 8;
        if (x < 0) x = 0;

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;

        g.fill(x - 1, y - 1, x + width + 1, y + height + 1, PANEL_BORDER);
        g.fill(x, y, x + width, y + height, PANEL_BG);

        String title = kills.getDisplayName().getString();
        if (title.isBlank()) title = "Aurora";
        g.fill(x + 1, y + 1, x + width - 1, y + titleHeight, TITLE_BG);
        g.fill(x + 3, y + 2, x + width - 3, y + titleHeight - 1, TITLE_BG_INNER);
        g.drawString(font, title, x + width / 2 - font.width(title) / 2, y + 5, TITLE_TEXT, false);

        int contentY = y + titleHeight;
        g.fill(x + 4, contentY + headerHeight - 1, x + width - 4, contentY + headerHeight, 0xFF4A4A58);
        g.drawString(font, "Time", x + 12, contentY + 2, HEADER_TEXT, false);
        g.drawString(font, "Kills", x + 84, contentY + 2, HEADER_TEXT, false);
        g.drawString(font, "Fantasmas", x + 118, contentY + 2, HEADER_TEXT, false);

        int rowY = contentY + headerHeight;
        for (Row row : rows) {
            g.fill(x + 8, rowY + 2, x + 11, rowY + rowHeight - 3, row.color);
            g.drawString(font, row.name, x + 16, rowY + 4, VALUE_TEXT, false);
            String killsText = Integer.toString(row.kills);
            g.drawString(font, killsText, x + 92 - font.width(killsText), rowY + 4, VALUE_TEXT, false);
            drawGhosts(g, x + 118, rowY + 3, row.elims, row.color);
            rowY += rowHeight;
        }
    }

    private static Map<String, Integer> readScores(Scoreboard board, Objective objective) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Score score : board.getPlayerScores(objective)) {
            result.put(score.getOwner().toLowerCase(java.util.Locale.ROOT), score.getScore());
        }
        return result;
    }

    private static List<Row> buildRows(Scoreboard board, Map<String, Integer> kills, Map<String, Integer> elims) {
        Set<String> ids = new LinkedHashSet<>(kills.keySet());
        ids.addAll(elims.keySet());
        List<Row> rows = new ArrayList<>();
        for (String id : ids) {
            PlayerTeam team = board.getPlayerTeam(id);
            if (team == null) continue;
            rows.add(new Row(id, team.getDisplayName().getString(), kills.getOrDefault(id, 0),
                    elims.getOrDefault(id, 0), colorOf(team)));
        }

        if (rows.isEmpty()) {
            rows.add(new Row("azul", "Azul", 0, 0, colorOf(ChatFormatting.BLUE)));
            rows.add(new Row("verde", "Verde", 0, 0, colorOf(ChatFormatting.GREEN)));
            rows.add(new Row("amarelo", "Amarelo", 0, 0, colorOf(ChatFormatting.YELLOW)));
            rows.add(new Row("vermelho", "Vermelho", 0, 0, colorOf(ChatFormatting.RED)));
        } else {
            rows.sort(Comparator.comparingInt((Row row) -> {
                int index = ORDER.indexOf(row.id);
                return index < 0 ? 100 : index;
            }).thenComparing(row -> row.name));
        }
        return rows;
    }

    private static int colorOf(PlayerTeam team) {
        return colorOf(team == null ? null : team.getColor());
    }

    private static int colorOf(ChatFormatting formatting) {
        if (formatting == null) return 0xFF55FFFF;
        Integer rgb = formatting.getColor();
        return rgb == null ? 0xFFFFFFFF : 0xFF000000 | rgb;
    }

    private static void drawGhosts(GuiGraphics g, int x, int y, int count, int color) {
        int shown = Math.min(count, 7);
        for (int i = 0; i < shown; i++) {
            int gx = x + i * 9;
            g.fill(gx + 1, y, gx + 6, y + 1, color);
            g.fill(gx, y + 1, gx + 7, y + 6, color);
            g.fill(gx + 1, y + 6, gx + 2, y + 8, color);
            g.fill(gx + 4, y + 6, gx + 5, y + 8, color);
            g.fill(gx + 1, y + 7, gx + 2, y + 8, 0xFF1B1B22);
            g.fill(gx + 4, y + 7, gx + 5, y + 8, 0xFF1B1B22);
        }
        if (count > 7) {
            g.drawString(Minecraft.getInstance().font, "+" + (count - 7), x + 63, y + 2, HEADER_TEXT, false);
        }
    }

    private record Row(String id, String name, int kills, int elims, int color) {
    }
}
