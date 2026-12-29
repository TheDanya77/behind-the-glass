package dev.danya.behindtheglass.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.danya.behindtheglass.client.model.DisguiseModel;
import dev.danya.behindtheglass.client.model.TenantModel;
import dev.danya.behindtheglass.entity.MimicEntity;
import dev.danya.behindtheglass.entity.TenantEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;

/** A player on the outside, the Tenant on the inside. While it changes, both are drawn. */
public class MimicRenderer extends HauntRenderer<TenantEntity, TenantModel> {
    private static final float HIDDEN_SIZE = 0.5F;

    private final DisguiseRenderer wide;
    private final DisguiseRenderer slim;

    public MimicRenderer(EntityRendererProvider.Context context, TenantModel model) {
        super(context, model, "tenant", 0.4F);
        this.wide = new DisguiseRenderer(context, false);
        this.slim = new DisguiseRenderer(context, true);
    }

    public static PlayerSkin skin(MimicEntity entity) {
        return DisguiseRenderer.skin(entity);
    }

    @Override
    public void render(TenantEntity entity, float yaw, float partialTick, PoseStack stack, MultiBufferSource buffers, int light) {
        if (!(entity instanceof MimicEntity mimic) || !mimic.isDisguised()) {
            super.render(entity, yaw, partialTick, stack, buffers, light);
            return;
        }
        float time = mimic.transformTime(partialTick);
        if (DisguiseModel.shed(time) < 1) {
            DisguiseRenderer skin = DisguiseRenderer.skin(mimic).model() == PlayerSkin.Model.SLIM ? this.slim : this.wide;
            skin.render(mimic, yaw, partialTick, stack, buffers, light);
        }
        if (time > MimicEntity.TURNED_AT) super.render(entity, yaw, partialTick, stack, buffers, light);
    }

    @Override
    protected void scale(TenantEntity entity, PoseStack stack, float partialTick) {
        super.scale(entity, stack, partialTick);
        if (!(entity instanceof MimicEntity mimic) || !mimic.isDisguised()) return;
        float time = mimic.transformTime(partialTick);
        float burst = 1 - DisguiseModel.shed(time);
        // Small enough to stay inside the skin until that breaks. Then it straightens up at once.
        float size = Mth.lerp(1 - burst * burst * burst, Mth.lerp(DisguiseModel.grow(time), HIDDEN_SIZE, 0.72F), 1);
        stack.scale(size, size, size);
    }

    /** The name belongs to the friend. */
    @Override
    protected boolean shouldShowName(TenantEntity entity) {
        return false;
    }
}
