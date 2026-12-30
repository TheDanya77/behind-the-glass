package dev.danya.behindtheglass.item;

import dev.danya.behindtheglass.client.DiaryScreen;
import dev.danya.behindtheglass.haunt.StoryPlaces;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** One part of the story. The pages are in the language files, so everybody reads them in their own language. */
public class DiaryItem extends Item {
    private final int volume;
    private final int pages;

    public DiaryItem(int volume, int pages) {
        super(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
        this.volume = volume;
        this.pages = pages;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // A dedicated server never gets into this branch, so it never loads the client class.
        if (level.isClientSide()) DiaryScreen.open(this.volume, this.pages);
        if (this.volume == 1 && player instanceof ServerPlayer reader) StoryPlaces.giveFirstMap(reader);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("book.behindtheglass." + this.volume + ".title").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
