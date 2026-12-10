package com.aurorastudios.books.server;

import com.aurorastudios.books.AuroraBooks;
import com.aurorastudios.books.convert.SmartBooksScholarConverter;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.Command;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * {@code /aurora_books export_scholar}: converts the SmartBooks document held in the
 * main hand into an editable Scholar (writable) book and gives it to the player.
 *
 * <p>SmartBooks keeps the document JSON on the server at
 * {@code <world>/smartbooks/books/<book_id>/book.json} (its own {@code BookStorage}
 * layout); in singleplayer the client-side copy under
 * {@code config/smartbooks/books/<book_id>/book.json} is used as a fallback. Only the
 * paths are replicated here — no SmartBooks classes are referenced, so Aurora Books
 * keeps building without that jar on the compile classpath.
 */
@Mod.EventBusSubscriber(modid = AuroraBooks.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SmartBooksExportCommand {

    private static final Pattern SAFE_BOOK_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final int MAX_IMAGE_DIMENSION = 256;
    private static final long MAX_SOURCE_BYTES = 4L * 1024 * 1024;

    private SmartBooksExportCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("aurora_books")
                .then(Commands.literal("export_scholar").executes(ctx -> run(ctx.getSource().getPlayerOrException()))));
    }

    private static int run(ServerPlayer player) {
        ItemStack held = player.getMainHandItem();
        String itemId = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
        if (!"smartbooks:smart_book".equals(itemId)) {
            player.sendSystemMessage(Component.literal(
                    "Segure um Smart Book na mão principal para exportar."));
            return 0;
        }
        CompoundTag tag = held.getTag();
        String bookId = tag != null ? tag.getString("book_id") : "";
        if (bookId == null || !SAFE_BOOK_ID.matcher(bookId).matches() || bookId.contains("..")) {
            player.sendSystemMessage(Component.literal(
                    "Este Smart Book não tem um documento salvo (sem book_id). Abra o editor, escreva algo e salve primeiro."));
            return 0;
        }

        MinecraftServer server = player.getServer();
        Optional<JsonObject> document = loadDocument(server, bookId);
        if (document.isEmpty()) {
            player.sendSystemMessage(Component.literal(
                    "Documento do SmartBooks não encontrado no servidor (" + bookId + "). Edite e salve o documento e tente de novo."));
            return 0;
        }

        SmartBooksScholarConverter.Result result = SmartBooksScholarConverter.convert(
                document.get(), source -> importImage(player, server, source));

        ItemStack out = new ItemStack(Items.WRITABLE_BOOK);
        CompoundTag outTag = out.getOrCreateTag();
        ListTag pages = new ListTag();
        for (String page : result.pages()) pages.add(StringTag.valueOf(page));
        outTag.put("pages", pages);
        outTag.putString("title", result.title());
        outTag.putString("author", result.author());

        if (!result.images().isEmpty()) {
            List<BookIllustrations.Entry> entries = new ArrayList<>();
            for (var converted : result.images()) {
                int[] size = {100, 42};
                for (var info : BookImageStore.list()) {
                    if (info.slot() == converted.slot() && info.width() > 0 && info.height() > 0) {
                        double scale = Math.min(100.0 / info.width(), 72.0 / info.height());
                        size[0] = Math.max(1, (int) Math.round(info.width() * scale));
                        size[1] = Math.max(1, (int) Math.round(info.height() * scale));
                        break;
                    }
                }
                entries.add(new BookIllustrations.Entry(converted.page(), converted.slot(),
                        (114 - size[0]) / 2, (128 - size[1]) / 2, size[0], size[1]));
            }
            BookIllustrations.write(out, entries);
        }

        if (!player.getInventory().add(out)) {
            player.drop(out, false);
        }

        StringBuilder message = new StringBuilder()
                .append("Documento exportado para o livro do Scholar com ")
                .append(result.pages().size()).append(" página(s)");
        if (result.imagesImported() > 0) {
            message.append(", ").append(result.imagesImported()).append(" imagem(ns) importada(s)");
        }
        if (result.imagesSkipped() > 0) {
            message.append(", ").append(result.imagesSkipped()).append(" imagem(ns) ignorada(s) (URLs ainda não são importadas)");
        }
        if (result.overflowMerged()) {
            message.append(" — o documento passou de 100 páginas, o excedente foi juntado na última");
        }
        message.append('.');
        player.sendSystemMessage(Component.literal(message.toString()));
        AuroraBooks.LOGGER.info("Exported SmartBooks document {} to Scholar book for {} ({} pages, {} images imported, {} skipped)",
                bookId, player.getName().getString(), result.pages().size(), result.imagesImported(), result.imagesSkipped());
        return Command.SINGLE_SUCCESS;
    }

    private static Optional<JsonObject> loadDocument(MinecraftServer server, String bookId) {
        Path serverPath = server.getWorldPath(LevelResource.ROOT)
                .resolve("smartbooks").resolve("books").resolve(bookId).resolve("book.json");
        Path clientPath = server.getServerDirectory().toPath()
                .resolve("config").resolve("smartbooks").resolve("books").resolve(bookId).resolve("book.json");
        for (Path candidate : new Path[]{serverPath, clientPath}) {
            try {
                if (Files.isRegularFile(candidate)) {
                    return Optional.ofNullable(JsonParser.parseString(Files.readString(candidate)).getAsJsonObject());
                }
            } catch (Exception e) {
                AuroraBooks.LOGGER.warn("Could not read SmartBooks document at {}", candidate, e);
            }
        }
        return Optional.empty();
    }

    private static Integer importImage(ServerPlayer player, MinecraftServer server, String source) {
        byte[] raw = decodeSource(server, source);
        if (raw == null) return null;
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(raw));
        } catch (IOException e) {
            return null;
        }
        if (image == null) return null;

        try {
            BufferedImage scaled = scaleDown(image);
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            if (!ImageIO.write(scaled, "png", png)) return null;
            return BookImageStore.storeImported(player, "smartbooks.png", png.toByteArray())
                    .map(stored -> {
                        int slot = BookImageStore.slotOf(stored.id());
                        return slot > 0 ? slot : null;
                    })
                    .orElse(null);
        } catch (Exception e) {
            AuroraBooks.LOGGER.warn("Could not import SmartBooks image", e);
            return null;
        }
    }

    private static byte[] decodeSource(MinecraftServer server, String source) {
        if (source == null || source.isBlank()) return null;
        String trimmed = source.trim();
        if (trimmed.startsWith("data:")) {
            int comma = trimmed.indexOf(',');
            if (comma < 0) return null;
            try {
                return Base64.getMimeDecoder().decode(trimmed.substring(comma + 1));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            // v1: remote URLs are not fetched server-side. Local/data images cover the editor's file picker.
            return null;
        }
        Path[] roots = {
                server.getWorldPath(LevelResource.ROOT),
                server.getServerDirectory().toPath()
        };
        for (Path root : roots) {
            try {
                Path resolved = root.resolve(trimmed).normalize();
                if (resolved.startsWith(root.normalize()) && Files.isRegularFile(resolved)
                        && Files.size(resolved) <= MAX_SOURCE_BYTES) {
                    return Files.readAllBytes(resolved);
                }
            } catch (Exception ignored) {
                // try next candidate root
            }
        }
        return null;
    }

    private static BufferedImage scaleDown(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int max = Math.max(width, height);
        if (max <= MAX_IMAGE_DIMENSION) return image;
        double scale = (double) MAX_IMAGE_DIMENSION / max;
        int newWidth = Math.max(1, (int) Math.round(width * scale));
        int newHeight = Math.max(1, (int) Math.round(height * scale));
        BufferedImage scaled = new BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(image, 0, 0, newWidth, newHeight, null);
        graphics.dispose();
        return scaled;
    }
}
