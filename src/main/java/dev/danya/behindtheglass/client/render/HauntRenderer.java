package dev.danya.behindtheglass.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.danya.behindtheglass.BehindTheGlass;
import dev.danya.behindtheglass.client.model.HauntModel;
import dev.danya.behindtheglass.entity.Action;
import dev.danya.behindtheglass.entity.HauntEntity;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

public class HauntRenderer<T extends HauntEntity, M extends HauntModel<T>> extends MobRenderer<T, M> {
    private final ResourceLocation texture;
    /** For crumbling to dust. The alpha channel says when each texel disappears. */
    private final ResourceLocation dust;
    private final float scale;

    /** The models have 32 units per block instead of 16, which gives twice the detail. */
    public HauntRenderer(EntityRendererProvider.Context context, M model, String name, float shadow) {
        this(context, model, name, shadow, 0.5F);
    }

    public HauntRenderer(EntityRendererProvider.Context context, M model, String name, float shadow, float scale) {
        super(context, model, shadow);
        this.scale = scale;
        this.texture = BehindTheGlass.id("textures/entity/" + name + ".png");
        this.dust = BehindTheGlass.id("textures/entity/" + name + "_dust.png");
        RenderType eyes = RenderType.eyes(BehindTheGlass.id("textures/entity/" + name + "_eyes.png"));
        this.addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return eyes;
            }

            @Override
            public void render(PoseStack stack, MultiBufferSource buffers, int light, T entity, float swing, float amount, float partialTick, float age, float headYaw, float headPitch) {
                if (entity.hasGlowingEyes()) super.render(stack, buffers, light, entity, swing, amount, partialTick, age, headYaw, headPitch);
            }
        });
    }

    @Override
    public void render(T entity, float yaw, float partialTick, PoseStack stack, MultiBufferSource buffers, int light) {
        float offset = entity.arrivalOffset(partialTick);
        stack.pushPose();
        stack.translate(0, offset, 0);
        super.render(entity, yaw, partialTick, stack, buffers, light);
        stack.popPose();
        if (entity.getAction() == Action.STAND && !entity.isInvisible() && entity.hasGlowingEyes()) EyeShine.render(entity, this.entityRenderDispatcher.camera.getPosition(), stack, buffers);
    }

    @Override
    protected void scale(T entity, PoseStack stack, float partialTick) {
        stack.scale(this.scale, this.scale, this.scale);
    }

    /** The models are bigger than the hitboxes, so do not hide them at the edge of the screen. */
    @Override
    public boolean shouldRender(T entity, Frustum frustum, double x, double y, double z) {
        return super.shouldRender(entity, frustum, x, y, z) || entity.distanceToSqr(x, y, z) < 64 || entity.arrivalOffset(1) != 0;
    }

    /** When it is dead, holes grow in the texture, like in the Ender Dragon. */
    @Nullable
    @Override
    protected RenderType getRenderType(T entity, boolean visible, boolean translucent, boolean glowing) {
        return this.model.isCrumbling() ? RenderType.dragonExplosionAlpha(this.dust) : super.getRenderType(entity, visible, translucent, glowing);
    }

    /** No shadow on the ground before it is there. */
    @Override
    protected float getShadowRadius(T entity) {
        return super.getShadowRadius(entity) * Math.max(0, 1 - Math.abs(entity.arrivalOffset(1))) * (1 - entity.crumbled(1));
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
