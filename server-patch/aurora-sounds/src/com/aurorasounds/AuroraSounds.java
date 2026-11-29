package com.aurorasounds;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * AuroraSounds resolve os dois problemas de uma vez:
 *
 *  - tempo real: /aurorasounds play <id> toca o som para todos os online;
 *  - salvo: o ZIP do resource pack fica na release, uma cópia fica na host
 *    (plugins/AuroraSounds/) e o cliente guarda o pack em cache.
 *
 * Nenhum restart do servidor ou relançamento do modpack é necessário depois
 * que o ZIP é atualizado: basta /aurorasounds sync.
 */
public final class AuroraSounds extends JavaPlugin implements Listener {

    private static final String DEFAULT_PACK_URL =
            "https://github.com/vickyAqui/aurora-launcher/releases/download/modpack/aurora_mortis_pack.zip";

    private Path audioDir;
    private Path packFile;
    private String packUrl;
    private byte[] lastHashBytes;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadSettings();
        getCommand("aurorasounds").setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("AuroraSounds ativo. Pack: " + packUrl);
        syncAndPush(Bukkit.getConsoleSender());
    }

    private void reloadSettings() {
        reloadConfig();
        String configured = getConfig().getString("pack-url", DEFAULT_PACK_URL);
        packUrl = configured == null || configured.isBlank() ? DEFAULT_PACK_URL : configured.trim();
        audioDir = getDataFolder().toPath().resolve("audio");
        packFile = getDataFolder().toPath().resolve("aurora_mortis_pack.zip");
        try {
            Files.createDirectories(audioDir);
        } catch (IOException e) {
            getLogger().warning("Nao foi possivel criar " + audioDir + ": " + e.getMessage());
        }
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
            case "sync", "pack" -> syncAndPush(sender);
            case "play" -> {
                if (args.length < 2) {
                    sender.sendMessage("§eUso: /aurorasounds play <id>");
                    return true;
                }
                String id = validId(args[1]);
                if (id == null) {
                    sender.sendMessage("§cID invalido. Use letras minusculas, numeros e _.");
                    return true;
                }
                playToAll(id);
                sender.sendMessage("§aTocando §faurora_mortis:" + id + " §apara todos.");
            }
            case "stop" -> {
                if (args.length < 2) {
                    sender.sendMessage("§eUso: /aurorasounds stop <id>");
                    return true;
                }
                String id = validId(args[1]);
                if (id == null) {
                    sender.sendMessage("§cID invalido.");
                    return true;
                }
                Bukkit.dispatchCommand(
                        Bukkit.getConsoleSender(),
                        "stopsound @a master aurora_mortis:" + id
                );
                sender.sendMessage("§aSom parado para todos.");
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
            case "reload" -> {
                reloadSettings();
                sender.sendMessage("§aConfig recarregada.");
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§aAuroraSounds:");
        sender.sendMessage("§f/aurorasounds sync §7- baixa o pack, salva na host e envia a todos");
        sender.sendMessage("§f/aurorasounds play <id> §7- toca agora para todos");
        sender.sendMessage("§f/aurorasounds stop <id> §7- para o som para todos");
        sender.sendMessage("§f/aurorasounds list §7- lista os .ogg salvos");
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

    private void playToAll(String id) {
        // Bukkit playSound(String) resolve o nome no registro do servidor; sounds de
        // resource pack nao existem la. O comando vanilla envia o identificador direto.
        Bukkit.dispatchCommand(
                Bukkit.getConsoleSender(),
                "playsound aurora_mortis:" + id + " master @a"
        );
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (lastHashBytes != null) {
            player.setResourcePack(packUrl, lastHashBytes);
        } else {
            getServer().getScheduler().runTaskLater(this,
                    () -> syncAndPush(Bukkit.getConsoleSender()), 20L);
        }
    }

    private void syncAndPush(CommandSender sender) {
        String url = packUrl;
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            try {
                byte[] zip = download(url);
                byte[] hash = sha1(zip);
                Files.write(packFile, zip);
                extractOggs(zip, audioDir);
                lastHashBytes = hash;

                String shortHash = hex(hash).substring(0, 8);
                getServer().getScheduler().runTask(this, () -> {
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        player.setResourcePack(url, hash);
                    }
                    sender.sendMessage("§aPack sincronizado e enviado (" + shortHash + ").");
                });
            } catch (Exception e) {
                getLogger().warning("Falha ao sincronizar pack: " + e.getMessage());
                getServer().getScheduler().runTask(this,
                        () -> sender.sendMessage("§cFalha ao sincronizar: " + e.getMessage()));
            }
        });
    }

    private static byte[] download(String urlString) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlString).openConnection();
        connection.setInstanceFollowRedirects(true);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(60000);
        connection.setRequestProperty("User-Agent", "AuroraSounds/1.0");
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IOException("HTTP " + status + " em " + urlString);
        }
        try (InputStream input = connection.getInputStream()) {
            return input.readAllBytes();
        } finally {
            connection.disconnect();
        }
    }

    private static byte[] sha1(byte[] bytes) throws Exception {
        return MessageDigest.getInstance("SHA-1").digest(bytes);
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder();
        for (byte value : bytes) {
            result.append(String.format("%02x", value));
        }
        return result.toString();
    }

    private static void extractOggs(byte[] zip, Path target) throws IOException {
        try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = input.getNextEntry()) != null) {
                if (entry.isDirectory() || !entry.getName().endsWith(".ogg")) {
                    continue;
                }
                String name = entry.getName();
                name = name.substring(name.lastIndexOf('/') + 1);
                if (!name.matches("[a-z0-9_]+\\.ogg")) {
                    continue;
                }
                Files.copy(input, target.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                input.closeEntry();
            }
        }
    }
}
