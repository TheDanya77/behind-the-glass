package dev.danya.behindtheglass.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;

/** Opens the diary in the book screen of the game. */
public final class DiaryScreen {
    public static void open(int volume, int pages) {
        List<Component> text = new ArrayList<>();
        for (int page = 1; page <= pages; page++) text.add(Component.translatable("book.behindtheglass." + volume + "." + page));
        Minecraft.getInstance().setScreen(new BookViewScreen(new BookViewScreen.BookAccess(text)));
    }

    private DiaryScreen() {}
}
