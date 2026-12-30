package dev.danya.behindtheglass.client.render;

import dev.danya.behindtheglass.client.model.SnatcherModel;
import dev.danya.behindtheglass.entity.SnatcherEntity;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** The light shines through its wings. */
public class SnatcherRenderer extends HauntRenderer<SnatcherEntity, SnatcherModel> {
    public SnatcherRenderer(EntityRendererProvider.Context context, SnatcherModel model) {
        super(context, model, "snatcher", 0.7F);
    }

    @Nullable
    @Override
    protected RenderType getRenderType(SnatcherEntity entity, boolean visible, boolean translucent, boolean glowing) {
        return visible && !this.model.isCrumbling() ? RenderType.entityTranslucent(this.getTextureLocation(entity)) : super.getRenderType(entity, visible, translucent, glowing);
    }
}
