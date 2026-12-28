package dev.danya.behindtheglass.item;

import dev.danya.behindtheglass.ModRegistry;
import dev.danya.behindtheglass.entity.Grip;
import dev.danya.behindtheglass.entity.HauntEntity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.entity.PartEntity;

/** Ordinary swords for everything else, but made for the monsters of this mod. */
public class HunterSword extends SwordItem {
    /** What a blade does besides the damage. */
    public enum Power {
        /** Whoever it cut can be seen through walls. */
        MARK,
        /** Whoever is carried is dropped, softly. */
        FREE,
        /** Gives back some health. */
        DRAIN
    }

    private static final Tier NIGHT_GLASS = new SimpleTier(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1300, 8, 3, 15, () -> Ingredient.of(ModRegistry.NIGHT_GLASS.get()));
    /** Extra damage against the monsters, as a part of the damage of the hit. A weak hit gets a weak bonus. */
    private static final float BONUS = 1;
    private static final int MARK_TICKS = 200;
    private static final float DRAIN = 2;
    private static final int DRAIN_COOLDOWN = 30;

    private final Power power;

    public HunterSword(Power power, int damage, float speed) {
        super(NIGHT_GLASS, new Properties().rarity(Rarity.RARE).attributes(SwordItem.createAttributes(NIGHT_GLASS, damage, speed)));
        this.power = power;
    }

    @Override
    public float getAttackDamageBonus(Entity target, float damage, DamageSource source) {
        // The tentacles of the Gallows are entities of their own.
        Entity whole = target instanceof PartEntity<?> part ? part.getParent() : target;
        return super.getAttackDamageBonus(target, damage, source) + (whole instanceof HauntEntity ? damage * BONUS : 0);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (target instanceof HauntEntity monster && !attacker.level().isClientSide()) this.use(monster, attacker);
        return super.hurtEnemy(stack, target, attacker);
    }

    private void use(HauntEntity monster, LivingEntity attacker) {
        switch (this.power) {
            case MARK -> monster.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_TICKS));
            case FREE -> {
                if (!(monster instanceof Grip.Holder holder) || !monster.isVehicle()) return;
                holder.letGo();
                attacker.level().playSound(null, attacker.blockPosition(), SoundEvents.LEASH_KNOT_BREAK, SoundSource.PLAYERS, 2, 0.7F);
            }
            case DRAIN -> {
                if (!(attacker instanceof Player player) || player.getCooldowns().isOnCooldown(this)) return;
                player.heal(DRAIN);
                player.getCooldowns().addCooldown(this, DRAIN_COOLDOWN);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(this.getDescriptionId() + ".story").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        lines.add(Component.translatable("tooltip.behindtheglass.hunter").withStyle(ChatFormatting.RED));
        lines.add(Component.translatable(this.getDescriptionId() + ".power").withStyle(ChatFormatting.GRAY));
    }
}
