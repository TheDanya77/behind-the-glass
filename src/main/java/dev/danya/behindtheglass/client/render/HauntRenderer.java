package dev.danya.behindtheglass.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.danya.behindtheglass.BehindTheGlass;
import dev.danya.behindtheglass.client.model.HauntModel;
import dev.danya.behindtheglass.entity.HauntEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

public class HauntRenderer<T extends HauntEntity, M extends HauntModel<T>> extends MobRenderer<T, M> {
    private final ResourceLocation texture;

    public HauntRenderer(EntityRendererProvider.Context context, M model, String name, float shadow) {
        super(context, model, shadow);
        this.texture = BehindTheGlass.id("textures/entity/" + name + ".png");
        RenderType eyes = RenderType.eyes(BehindTheGlass.id("textures/entity/" + name + "_eyes.png"));
        this.addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return eyes;
            }
        });
    }

    /** The models have 32 units per block instead of 16, which gives twice the detail. */
    @Override
    protected void scale(T entity, PoseStack stack, float partialTick) {
        stack.scale(0.5F, 0.5F, 0.5F);
    }

    /** The models are bigger than the hitboxes, so do not hide them at the edge of the screen. */
    @Override
    public boolean shouldRender(T entity, Frustum frustum, double x, double y, double z) {
        return super.shouldRender(entity, frustum, x, y, z) || entity.distanceToSqr(x, y, z) < 64;
    }

    @Override
    protected float getFlipDegrees(T entity) {
        return 0;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return this.texture;
    }
}
