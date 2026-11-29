package com.aurorasounds;

import com.google.gson.Gson;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * AuroraSounds: a host é a única fonte persistente dos áudios.
 *
 * O painel envia o arquivo para cá via uma fila com token; o plugin salva em
 * plugins/AuroraSounds/audio/<id>.ogg e entrega os bytes aos jogadores pelo
 * canal aurora_mortis:sounds. O cliente não grava nada e não usa resource pack.
 */
public final class AuroraSounds extends JavaPlugin implements Listener {

    private static final String CHANNEL = "aurora_mortis:sounds";
    private static final String DEFAULT_PANEL =
            "https://aurora-admin-0gu0.onrender.com";
    private static final int CHUNK_SIZE = 64 * 1024;
    private static final Gson GSON = new Gson();

    private Path audioDir;
    private Path cursorFile;
    private String panelBase;
    private String panelToken;
    private long pollTicks;
    private long cursor;
    private final AtomicBoolean polling = new AtomicBoolean(false);

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadSettings();
        getCommand("aurorasounds").setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
        Bukkit.getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
        getServer().getScheduler().runTaskTimerAsynchronously(
                this, this::pollPanel, 20L, pollTicks);
        getLogger().info("AuroraSounds ativo. Painel: " + panelBase);
    }

    @Override
    public void onDisable() {
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(this, CHANNEL);
    }

    private void reloadSettings() {
        reloadConfig();
        String base = getConfig().getString("panel-base", DEFAULT_PANEL);
        panelBase = base == null || base.isBlank() ? DEFAULT_PANEL : trimTrailingSlash(base.trim());
        String token = getConfig().getString("panel-token", "change-me");
        panelToken = token == null || token.isBlank() ? "change-me" : token.trim();
        pollTicks = Math.max(20L, getConfig().getLong("poll-seconds", 5L) * 20L);
        audioDir = getDataFolder().toPath().resolve("audio");
        cursorFile = getDataFolder().toPath().resolve("last-command.txt");
        try {
            Files.createDirectories(audioDir);
            cursor = Files.exists(cursorFile)
                    ? Long.parseLong(Files.readString(cursorFile).trim())
                    : 0L;
        } catch (Exception e) {
            getLogger().warning("Falha ao preparar arquivos locais: " + e.getMessage());
            cursor = 0L;
        }
    }

    private static String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("aurorasounds.admin")) {
            sender.sendMessage("§cSem permissao.");
            return true;
        }
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "sync" -> {
                broadcastManifest();
                sender.sendMessage("§aManifesto enviado a todos os jogadores online.");
            }
            case "play", "stop" -> {
                if (args.length < 2) {
                    sender.sendMessage("§eUso: /aurorasounds " + args[0] + " <id>");
                    return true;
                }
                String id = validId(args[1]);
                if (id == null) {
                    sender.sendMessage("§cID invalido.");
                    return true;
                }
                byte[] message = args[0].equalsIgnoreCase("play") ? messagePlay(id) : messageStop(id);
                Bukkit.getScheduler().runTask(this, () -> sendToAll(message));
                sender.sendMessage("§aComando enviado para todos: " + args[0] + " " + id);
            }
            case "list" -> {
                sender.sendMessage("§aSons salvos na host:");
                try (var stream = Files.list(audioDir)) {
                    stream.filter(path -> path.toString().endsWith(".ogg"))
                            .forEach(path -> sender.sendMessage("§f- " + baseName(path.getFileName().toString())));
                } catch (IOException e) {
                    sender.sendMessage("§cErro ao listar: " + e.getMessage());
                }
            }
            case "poll" -> {
                Bukkit.getScheduler().runTaskAsynchronously(this, this::pollPanel);
                sender.sendMessage("§aConsulta ao painel iniciada.");
            }
            case "reload" -> {
                reloadSettings();
                sender.sendMessage("§aConfig recarregada.");
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§aAuroraSounds (host é a unica fonte):");
        sender.sendMessage("§f/aurorasounds sync §7- reenvia o manifesto aos online");
        sender.sendMessage("§f/aurorasounds play <id> §7- toca para todos");
        sender.sendMessage("§f/aurorasounds stop <id> §7- para para todos");
        sender.sendMessage("§f/aurorasounds list §7- lista os .ogg da host");
        sender.sendMessage("§f/aurorasounds poll §7- consulta o painel agora");
        sender.sendMessage("§f/aurorasounds reload §7- recarrega config.yml");
    }

    private static String validId(String raw) {
        String id = raw.toLowerCase(Locale.ROOT);
        return id.matches("[a-z0-9_]+") ? id : null;
    }

    private static String baseName(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private void pollPanel() {
        if (!polling.compareAndSet(false, true)) return;
        try {
            String json = get(panelBase + "/api/aurora/sounds/commands?after=" + cursor);
            CommandResponse response = GSON.fromJson(json, CommandResponse.class);
            if (response == null || response.commands == null || response.commands.isEmpty()) return;

            List<Long> processed = new ArrayList<>();
            for (PanelCommand command : response.commands) {
                if (command.id <= cursor) continue;
                try {
                    applyCommand(command);
                    cursor = Math.max(cursor, command.id);
                    processed.add(command.id);
                    saveCursor();
                } catch (Exception e) {
                    getLogger().warning("Falha no comando " + command.id + " (" + command.type + "): " + e.getMessage());
                    break;
                }
            }

            if (!processed.isEmpty()) {
                post(panelBase + "/api/aurora/sounds/commands/ack",
                        GSON.toJson(Map.of("ids", processed)));
            }

            reportSounds();
        } catch (Exception e) {
            getLogger().warning("Falha ao consultar o painel: " + e.getMessage());
        } finally {
            polling.set(false);
        }
    }

    private void applyCommand(PanelCommand command) throws Exception {
        switch (command.type) {
            case "UPLOAD" -> {
                String id = validId(command.sound);
                if (id == null) throw new IllegalArgumentException("ID invalido: " + command.sound);
                byte[] bytes = downloadBytes(panelBase + command.url);
                if (command.sha1 == null || !sha1(bytes).equalsIgnoreCase(command.sha1)) {
                    throw new IllegalStateException("SHA-1 nao confere para " + id);
                }
                Files.write(audioDir.resolve(id + ".ogg"), bytes,
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                Bukkit.getScheduler().runTask(this, () -> broadcastManifest());
                getLogger().info("Audio salvo na host: " + id + ".ogg");
            }
            case "PLAY", "STOP" -> {
                String id = validId(command.sound);
                if (id == null) throw new IllegalArgumentException("ID invalido: " + command.sound);
                byte[] message = "PLAY".equals(command.type) ? messagePlay(id) : messageStop(id);
                Bukkit.getScheduler().runTask(this, () -> sendToAll(message));
            }
            case "DELETE" -> {
                String id = validId(command.sound);
                if (id == null) throw new IllegalArgumentException("ID invalido: " + command.sound);
                Files.deleteIfExists(audioDir.resolve(id + ".ogg"));
                Bukkit.getScheduler().runTask(this, () -> sendToAll(messageRemove(id)));
            }
            default -> getLogger().warning("Tipo de comando desconhecido: " + command.type);
        }
    }

    private void saveCursor() {
        try {
            Files.writeString(cursorFile, Long.toString(cursor));
        } catch (IOException e) {
            getLogger().warning("Nao foi possivel salvar o cursor: " + e.getMessage());
        }
    }

    private void reportSounds() {
        try {
            List<Map<String, Object>> reported = new ArrayList<>();
            for (Map.Entry<String, byte[]> entry : readSounds().entrySet()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", entry.getKey());
                item.put("sha1", sha1(entry.getValue()));
                item.put("size", entry.getValue().length);
                reported.add(item);
            }
            post(panelBase + "/api/aurora/sounds/report",
                    GSON.toJson(Map.of("sounds", reported)));
        } catch (Exception e) {
            getLogger().warning("Falha ao reportar os sons da host: " + e.getMessage());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> sendManifest(player), 20L);
    }

    private void broadcastManifest() {
        Bukkit.getScheduler().runTask(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) sendManifest(player);
        });
    }

    private void sendManifest(Player player) {
        if (!player.isOnline()) return;
        try {
            Map<String, byte[]> sounds = readSounds();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(0);
            out.writeInt(sounds.size());
            for (Map.Entry<String, byte[]> entry : sounds.entrySet()) {
                writeString(out, entry.getKey());
                out.writeInt(entry.getValue().length);
                writeString(out, sha1(entry.getValue()));
            }
            player.sendPluginMessage(this, CHANNEL, bytes.toByteArray());

            for (Map.Entry<String, byte[]> entry : sounds.entrySet()) {
                sendChunks(player, entry.getKey(), entry.getValue());
            }
        } catch (Exception e) {
            getLogger().warning("Falha ao enviar manifesto para " + player.getName() + ": " + e.getMessage());
        }
    }

    private void sendChunks(Player player, String id, byte[] data) {
        int total = (data.length + CHUNK_SIZE - 1) / CHUNK_SIZE;
        for (int index = 0; index < total; index++) {
            int from = index * CHUNK_SIZE;
            int length = Math.min(CHUNK_SIZE, data.length - from);
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(bytes);
                out.writeByte(1);
                writeString(out, id);
                out.writeInt(index);
                out.writeInt(total);
                out.writeInt(length);
                out.write(Arrays.copyOfRange(data, from, from + length));
                player.sendPluginMessage(this, CHANNEL, bytes.toByteArray());
            } catch (IOException e) {
                getLogger().warning("Falha ao enviar chunk de " + id + ": " + e.getMessage());
                return;
            }
        }
    }

    private Map<String, byte[]> readSounds() throws IOException {
        Map<String, byte[]> result = new LinkedHashMap<>();
        try (var stream = Files.list(audioDir)) {
            stream.filter(path -> path.toString().endsWith(".ogg"))
                    .sorted()
                    .forEach(path -> {
                        try {
                            result.put(baseName(path.getFileName().toString()), Files.readAllBytes(path));
                        } catch (IOException e) {
                            getLogger().warning("Falha ao ler " + path + ": " + e.getMessage());
                        }
                    });
        }
        return result;
    }

    private static byte[] messagePlay(String id) {
        return simpleMessage(2, id);
    }

    private static byte[] messageStop(String id) {
        return simpleMessage(3, id);
    }

    private static byte[] messageRemove(String id) {
        return simpleMessage(4, id);
    }

    private static byte[] simpleMessage(int type, String id) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(type);
            writeString(out, id);
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Mesmo formato de FriendlyByteBuf.writeUtf: VarInt de tamanho + UTF-8. */
    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, bytes.length);
        out.write(bytes);
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }

    private void sendToAll(byte[] message) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendPluginMessage(this, CHANNEL, message);
        }
    }

    private String get(String urlString) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(60000);
        connection.setRequestProperty("Authorization", "Bearer " + panelToken);
        try (InputStream input = connection.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } finally {
            connection.disconnect();
        }
    }

    private byte[] downloadBytes(String urlString) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(60000);
        connection.setRequestProperty("Authorization", "Bearer " + panelToken);
        try (InputStream input = connection.getInputStream()) {
            return input.readAllBytes();
        } finally {
            connection.disconnect();
        }
    }

    private void post(String urlString, String body) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("Authorization", "Bearer " + panelToken);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setDoOutput(true);
        try (OutputStream output = connection.getOutputStream()) {
            output.write(body.getBytes(StandardCharsets.UTF_8));
        }
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IOException("HTTP " + status + " em " + urlString);
        }
        connection.disconnect();
    }

    private static String sha1(byte[] bytes) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-1").digest(bytes);
        StringBuilder result = new StringBuilder();
        for (byte value : digest) result.append(String.format("%02x", value));
        return result.toString();
    }

    private static class CommandResponse {
        long cursor;
        List<PanelCommand> commands;
    }

    private static class PanelCommand {
        long id;
        String type;
        String sound;
        String sha1;
        String url;
    }
}
