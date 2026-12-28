package dev.danya.behindtheglass.client.render;

import dev.danya.behindtheglass.BehindTheGlass;
import dev.danya.behindtheglass.client.model.GallowsModel;
import dev.danya.behindtheglass.entity.GallowsEntity;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** Falls to dust when it dies: holes grow in the texture, like in the Ender Dragon. */
public class GallowsRenderer extends HauntRenderer<GallowsEntity, GallowsModel> {
    /** The alpha channel says when each texel disappears. */
    private static final ResourceLocation DUST = BehindTheGlass.id("textures/entity/gallows_dust.png");

    public GallowsRenderer(EntityRendererProvider.Context context, GallowsModel model) {
        super(context, model, "gallows", 0, 16 / GallowsModel.UNITS_PER_BLOCK);
    }

    @Nullable
    @Override
    protected RenderType getRenderType(GallowsEntity entity, boolean visible, boolean translucent, boolean glowing) {
        return this.model.isCrumbling() ? RenderType.dragonExplosionAlpha(DUST) : super.getRenderType(entity, visible, translucent, glowing);
    }
}
