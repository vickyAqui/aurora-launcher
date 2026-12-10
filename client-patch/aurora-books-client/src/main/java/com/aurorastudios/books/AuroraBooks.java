package com.aurorastudios.books;

import com.aurorastudios.books.network.BookImagePackets;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

@Mod(AuroraBooks.MOD_ID)
public final class AuroraBooks {
    public static final String MOD_ID = "aurora_books";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AuroraBooks() {
        BookImagePackets.register();
    }
}
