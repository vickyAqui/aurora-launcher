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
    private static final List<String> ORDER = List.of(
            "azul", "azul_claro", "ciano", "branco", "rosa", "roxo",
            "verde", "verde_claro", "preto", "vermelho", "amarelo", "laranja"
    );

    private static final List<DefaultTeam> DEFAULT_TEAMS = List.of(
            new DefaultTeam("azul", "Azul", ChatFormatting.BLUE),
            new DefaultTeam("azul_claro", "Azul-Claro", ChatFormatting.AQUA),
            new DefaultTeam("ciano", "Ciano", ChatFormatting.DARK_AQUA),
            new DefaultTeam("branco", "Branco", ChatFormatting.WHITE),
            new DefaultTeam("rosa", "Rosa", ChatFormatting.LIGHT_PURPLE),
            new DefaultTeam("roxo", "Roxo", ChatFormatting.DARK_PURPLE),
            new DefaultTeam("verde", "Verde", ChatFormatting.GREEN),
            new DefaultTeam("verde_claro", "Verde-Claro", ChatFormatting.DARK_GREEN),
            new DefaultTeam("preto", "Preto", ChatFormatting.DARK_GRAY),
            new DefaultTeam("vermelho", "Vermelho", ChatFormatting.RED),
            new DefaultTeam("amarelo", "Amarelo", ChatFormatting.YELLOW),
            new DefaultTeam("laranja", "Laranja", ChatFormatting.GOLD)
    );

    private static final int PANEL_BG = 0xB5101016;
    private static final int PANEL_BG_ALT = 0xC0181822;
    private static final int PANEL_BORDER = 0x805C5C70;
    private static final int PANEL_INNER = 0x20FFFFFF;
    private static final int TITLE_ACCENT = 0xFF7A4FD6;
    private static final int TITLE_TEXT = 0xFFF2F2F6;
    private static final int HEADER_TEXT = 0xFFB8B8C6;
    private static final int VALUE_TEXT = 0xFFF4F4F8;
    private static final int MUTED_TEXT = 0xFF9A9AA8;
    private static final int ROW_LINE = 0x25FFFFFF;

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
        Objective elims = board.m_83477_(ELIMS_OBJECTIVE);
        Map<String, Integer> killMap = kills == null ? Map.of() : readScores(board, kills);
        Map<String, Integer> elimMap = elims == null ? Map.of() : readScores(board, elims);
        List<Row> rows = buildRows(board, killMap, elimMap);
        // Sem objetivo/placar ainda: mostra os 12 times padrão para confirmar que o mod está ativo.
        addDefaultIfEmpty(rows);
        if (rows.isEmpty()) return;

        Font font = mc.f_91062_;
        // Título vem do displayName do objective (editável por admin no servidor).
        // Ex.: /scoreboard objectives modify aurora_kills displayname "Times"
        Component titleComponent = kills == null ? null : kills.m_83322_();
        String title = titleComponent == null ? "" : titleComponent.getString().trim();
        if (title.isBlank()) title = "Times";

        int rowHeight = 14;
        int titleHeight = 18;
        int headerHeight = 12;
        int padX = 8;
        int leftCol = xNameWidth(font, rows);
        int killsColX = padX + 10 + leftCol + 10;
        int killsLabel = font.m_92895_("Kills");
        int killsValueWidth = Math.max(killsLabel, maxKillsWidth(font, rows));
        int ghostsColX = killsColX + killsValueWidth + 14;
        int ghostsLabel = font.m_92895_("Elims");
        int ghostsValueWidth = Math.max(ghostsLabel, maxGhostsWidth(font, rows));
        int width = ghostsColX + ghostsValueWidth + padX;
        int minWidth = font.m_92895_(title) + padX * 2 + 8;
        if (width < minWidth) width = minWidth;
        if (width < 150) width = 150;

        int height = titleHeight + headerHeight + rows.size() * rowHeight + 6;
        int x = AuroraScoreboardConfig.isLeftSide() ? 8 : event.getWindow().m_85445_() - width - 8;
        int y = 8;
        if (x < 4) x = 4;

        GuiGraphics g = event.getGuiGraphics();

        g.m_280509_(x - 1, y - 1, x + width + 1, y + height + 1, PANEL_BORDER);
        g.m_280509_(x, y, x + width, y + height, PANEL_BG);
        g.m_280509_(x, y, x + width, y + 1, PANEL_INNER);

        // title
        g.m_280509_(x, y, x + width, y + titleHeight, PANEL_BG_ALT);
        g.m_280509_(x, y + titleHeight - 1, x + width, y + titleHeight, TITLE_ACCENT);
        g.m_280056_(font, title, x + width / 2 - font.m_92895_(title) / 2, y + 5, TITLE_TEXT, true);

        int contentY = y + titleHeight;
        g.m_280056_(font, "Time", x + padX + 10, contentY + 2, HEADER_TEXT, false);
        drawRight(g, font, "Kills", x + killsColX + killsValueWidth, contentY + 2, HEADER_TEXT);
        g.m_280056_(font, "Elims", x + ghostsColX, contentY + 2, HEADER_TEXT, false);
        g.m_280509_(x + 5, contentY + headerHeight - 1, x + width - 5, contentY + headerHeight, ROW_LINE);

        int rowY = contentY + headerHeight;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (i % 2 == 1) {
                g.m_280509_(x + 2, rowY, x + width - 2, rowY + rowHeight, 0x10FFFFFF);
            }
            g.m_280509_(x + 5, rowY + 2, x + 7, rowY + rowHeight - 2, row.color);
            g.m_280056_(font, trimName(font, row.name, leftCol), x + padX + 10, rowY + 3, VALUE_TEXT, false);

            String killsText = Integer.toString(row.kills);
            drawRight(g, font, killsText, x + killsColX + killsValueWidth, rowY + 3, row.kills > 0 ? VALUE_TEXT : MUTED_TEXT);

            drawGhosts(g, font, x + ghostsColX, rowY + 2, row.elims, row.color);
            rowY += rowHeight;
        }
    }

    private static String trimName(Font font, String name, int maxWidth) {
        if (font.m_92895_(name) <= maxWidth) return name;
        String trimmed = name;
        while (trimmed.length() > 1 && font.m_92895_(trimmed + "...") > maxWidth) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + "...";
    }

    private static int xNameWidth(Font font, List<Row> rows) {
        int w = font.m_92895_("Time");
        for (Row row : rows) {
            int rw = font.m_92895_(row.name);
            if (rw > w) w = rw;
        }
        return Math.min(w, 90);
    }

    private static int maxKillsWidth(Font font, List<Row> rows) {
        int w = 0;
        for (Row row : rows) {
            int rw = font.m_92895_(Integer.toString(row.kills));
            if (rw > w) w = rw;
        }
        return Math.max(w, font.m_92895_("0"));
    }

    private static int maxGhostsWidth(Font font, List<Row> rows) {
        int w = 0;
        for (Row row : rows) {
            int icons = Math.min(row.elims, 5) * 8;
            int extra = row.elims > 5 ? font.m_92895_("+" + (row.elims - 5)) + 2 : 0;
            int total = Math.max(icons, extra > 0 ? icons + extra : icons);
            if (row.elims <= 0) total = font.m_92895_("-");
            if (total > w) w = total;
        }
        return Math.max(w, font.m_92895_("-"));
    }

    private static void drawRight(GuiGraphics g, Font font, String text, int rightX, int y, int color) {
        g.m_280056_(font, text, rightX - font.m_92895_(text), y, color, false);
    }

    private static Map<String, Integer> readScores(Scoreboard board, Objective objective) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Object raw : board.m_83498_(objective)) {
            Score score = (Score) raw;
            String key = normalizeKey(score.m_83405_());
            if (!ORDER.contains(key)) continue;
            result.merge(key, score.m_83400_(), Integer::sum);
        }
        return result;
    }

    private static List<Row> buildRows(Scoreboard board, Map<String, Integer> kills, Map<String, Integer> elims) {
        Set<String> ids = new LinkedHashSet<>(kills.keySet());
        ids.addAll(elims.keySet());
        List<Row> rows = new ArrayList<>();
        for (String id : ids) {
            PlayerTeam team = findTeam(board, id);
            if (team == null) continue;
            Component display = team.m_83364_();
            String name = display == null ? team.m_5758_() : display.getString();
            rows.add(new Row(id, name, kills.getOrDefault(id, 0),
                    elims.getOrDefault(id, 0), colorOf(team.m_7414_())));
        }

        rows.sort(Comparator.comparingInt((Row row) -> {
            int index = ORDER.indexOf(row.id);
            return index < 0 ? 100 : index;
        }).thenComparing(row -> row.name));
        return rows;
    }

    /** Acha o time criado à mão mesmo com maiúscula/hífen (ex.: "Azul-Claro" -> "azul_claro"). */
    private static PlayerTeam findTeam(Scoreboard board, String id) {
        PlayerTeam exact = board.m_83489_(id);
        if (exact != null) return exact;
        PlayerTeam best = null;
        int bestPlayers = -1;
        for (PlayerTeam team : board.m_83491_()) {
            String key = normalizeKey(team.m_5758_());
            if (!id.equals(key)) {
                Component display = team.m_83364_();
                if (display == null || !id.equals(normalizeKey(display.getString()))) continue;
            }
            int players = team.m_6809_().size();
            boolean better = players > bestPlayers;
            if (!better && players == bestPlayers && best != null) {
                // Empate (time manual + alias em minúsculas): prefere o nome não todo minúsculo.
                String raw = team.m_5758_();
                better = !raw.equals(raw.toLowerCase(Locale.ROOT))
                        && best.m_5758_().equals(best.m_5758_().toLowerCase(Locale.ROOT));
            }
            if (better) {
                best = team;
                bestPlayers = players;
            }
        }
        return best;
    }

    private static String normalizeKey(String raw) {
        if (raw == null) return "";
        return raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
    }

    /** Sem objetivo/placar ainda: mostra os 12 times padrão para confirmar que o mod está ativo. */
    private static void addDefaultIfEmpty(List<Row> rows) {
        if (!rows.isEmpty()) return;
        for (DefaultTeam team : DEFAULT_TEAMS) {
            rows.add(new Row(team.id(), team.name(), 0, 0, colorOf(team.color())));
        }
    }

    private static int colorOf(ChatFormatting formatting) {
        if (formatting == null) return 0xFF55FFFF;
        Integer rgb = formatting.m_126665_();
        return rgb == null ? 0xFFFFFFFF : 0xFF000000 | rgb;
    }

    private static void drawGhosts(GuiGraphics g, Font font, int x, int y, int count, int color) {
        if (count <= 0) {
            g.m_280056_(font, "-", x, y + 1, MUTED_TEXT, false);
            return;
        }
        int shown = Math.min(count, 5);
        for (int i = 0; i < shown; i++) {
            int gx = x + i * 8;
            g.m_280509_(gx + 1, y, gx + 5, y + 1, color);
            g.m_280509_(gx, y + 1, gx + 6, y + 5, color);
            g.m_280509_(gx, y + 5, gx + 1, y + 7, color);
            g.m_280509_(gx + 2, y + 5, gx + 4, y + 7, color);
            g.m_280509_(gx + 5, y + 5, gx + 6, y + 7, color);
            g.m_280509_(gx + 1, y + 2, gx + 2, y + 4, 0xE0101018);
            g.m_280509_(gx + 4, y + 2, gx + 5, y + 4, 0xE0101018);
        }
        if (count > 5) {
            g.m_280056_(font, "+" + (count - 5), x + shown * 8 + 2, y + 1, HEADER_TEXT, false);
        }
    }

    private record Row(String id, String name, int kills, int elims, int color) {
    }

    private record DefaultTeam(String id, String name, ChatFormatting color) {
    }
}
