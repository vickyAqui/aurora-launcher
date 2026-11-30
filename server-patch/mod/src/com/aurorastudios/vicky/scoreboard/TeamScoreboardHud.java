package com.aurorastudios.vicky.scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.client.event.RenderGuiEvent;

/** Painel de times estilo servidor de minigames, lido do scoreboard vanilla. */
public final class TeamScoreboardHud {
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

    private TeamScoreboardHud() {
    }

    public static void onRender(RenderGuiEvent.Post event) {
        if (!AuroraScoreboardConfig.isEnabled()) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc == null || mc.f_91073_ == null || mc.f_91074_ == null) return;

        Scoreboard board = mc.f_91073_.m_6188_();
        Objective enabled = board.m_83477_("aurora_enabled");
        if (enabled != null) {
            Map<Objective, Score> global = board.m_83483_("global");
            Score flag = global == null ? null : global.get(enabled);
            if (flag != null && flag.m_83400_() == 0) return;
        }
        Objective kills = board.m_83477_(KILLS_OBJECTIVE);
        if (kills == null) return;

        Objective elims = board.m_83477_(ELIMS_OBJECTIVE);
        Map<String, Integer> killMap = readScores(board, kills);
        Map<String, Integer> elimMap = elims == null ? Map.of() : readScores(board, elims);
        List<Row> rows = buildRows(board, killMap, elimMap);
        if (rows.isEmpty()) return;

        int width = 188;
        int rowHeight = 18;
        int titleHeight = 19;
        int headerHeight = 14;
        int height = titleHeight + headerHeight + rows.size() * rowHeight + 6;
        int x = AuroraScoreboardConfig.isLeftSide()
                ? 8
                : event.getWindow().m_85445_() - width - 8;
        int y = 8;
        if (x < 0) x = 0;

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.f_91062_;

        g.m_280509_(x - 1, y - 1, x + width + 1, y + height + 1, PANEL_BORDER);
        g.m_280509_(x, y, x + width, y + height, PANEL_BG);

        Component titleComponent = kills.m_83322_();
        String title = titleComponent == null ? "" : titleComponent.getString();
        if (title.isBlank()) title = "Aurora";
        g.m_280509_(x + 1, y + 1, x + width - 1, y + titleHeight, TITLE_BG);
        g.m_280509_(x + 3, y + 2, x + width - 3, y + titleHeight - 1, TITLE_BG_INNER);
        g.m_280056_(font, title, x + width / 2 - font.m_92895_(title) / 2, y + 5, TITLE_TEXT, false);

        int contentY = y + titleHeight;
        g.m_280509_(x + 4, contentY + headerHeight - 1, x + width - 4, contentY + headerHeight, 0xFF4A4A58);
        g.m_280056_(font, "Time", x + 12, contentY + 2, HEADER_TEXT, false);
        g.m_280056_(font, "Kills", x + 84, contentY + 2, HEADER_TEXT, false);
        g.m_280056_(font, "Fantasmas", x + 118, contentY + 2, HEADER_TEXT, false);

        int rowY = contentY + headerHeight;
        for (Row row : rows) {
            g.m_280509_(x + 8, rowY + 2, x + 11, rowY + rowHeight - 3, row.color);
            g.m_280056_(font, row.name, x + 16, rowY + 4, VALUE_TEXT, false);
            String killsText = Integer.toString(row.kills);
            g.m_280056_(font, killsText, x + 92 - font.m_92895_(killsText), rowY + 4, VALUE_TEXT, false);
            drawGhosts(g, font, x + 118, rowY + 3, row.elims, row.color);
            rowY += rowHeight;
        }
    }

    private static Map<String, Integer> readScores(Scoreboard board, Objective objective) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Object raw : board.m_83498_(objective)) {
            Score score = (Score) raw;
            result.put(score.m_83405_().toLowerCase(Locale.ROOT), score.m_83400_());
        }
        return result;
    }

    private static List<Row> buildRows(Scoreboard board, Map<String, Integer> kills, Map<String, Integer> elims) {
        Set<String> ids = new LinkedHashSet<>(kills.keySet());
        ids.addAll(elims.keySet());
        List<Row> rows = new ArrayList<>();
        for (String id : ids) {
            PlayerTeam team = board.m_83489_(id);
            if (team == null) continue;
            Component display = team.m_83364_();
            String name = display == null ? team.m_5758_() : display.getString();
            rows.add(new Row(id, name, kills.getOrDefault(id, 0),
                    elims.getOrDefault(id, 0), colorOf(team.m_7414_())));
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

    private static int colorOf(ChatFormatting formatting) {
        if (formatting == null) return 0xFF55FFFF;
        Integer rgb = formatting.m_126665_();
        return rgb == null ? 0xFFFFFFFF : 0xFF000000 | rgb;
    }

    private static void drawGhosts(GuiGraphics g, Font font, int x, int y, int count, int color) {
        int shown = Math.min(count, 7);
        for (int i = 0; i < shown; i++) {
            int gx = x + i * 9;
            g.m_280509_(gx + 1, y, gx + 6, y + 1, color);
            g.m_280509_(gx, y + 1, gx + 7, y + 6, color);
            g.m_280509_(gx + 1, y + 6, gx + 2, y + 8, color);
            g.m_280509_(gx + 4, y + 6, gx + 5, y + 8, color);
            g.m_280509_(gx + 1, y + 7, gx + 2, y + 8, 0xFF1B1B22);
            g.m_280509_(gx + 4, y + 7, gx + 5, y + 8, 0xFF1B1B22);
        }
        if (count > 7) {
            g.m_280056_(font, "+" + (count - 7), x + 63, y + 2, HEADER_TEXT, false);
        }
    }

    private record Row(String id, String name, int kills, int elims, int color) {
    }
}
