package dev.danya.behindtheglass.client;

import com.mojang.authlib.GameProfile;
import dev.danya.behindtheglass.client.render.MimicRenderer;
import dev.danya.behindtheglass.entity.MimicEntity;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Map mods show everything that is not a player as a mob, and that would give the False Friend away.
 * So a player stands in the same place who exists only on this client and is never drawn, except for the shadow.
 * The False Friend itself counts as invisible as long as it pretends, which hides it from their radar.
 */
public final class MapGhosts {
    private static final Map<MimicEntity, Ghost> GHOSTS = new HashMap<>();
    /** Far away from the numbers that the server gives out. */
    private static int nextId = -1_700_000_000;

    static void register(IEventBus bus) {
        bus.addListener(MapGhosts::onJoin);
        bus.addListener(MapGhosts::onTick);
        bus.addListener(MapGhosts::onRender);
    }

    private static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof MimicEntity mimic) GHOSTS.put(mimic, null);
    }

    private static void onTick(ClientTickEvent.Post event) {
        for (Iterator<Map.Entry<MimicEntity, Ghost>> all = GHOSTS.entrySet().iterator(); all.hasNext();) {
            Map.Entry<MimicEntity, Ghost> entry = all.next();
            MimicEntity mimic = entry.getKey();
            Ghost ghost = entry.getValue();
            boolean gone = mimic.isRemoved() || mimic.level() != Minecraft.getInstance().level;
            if (gone || !mimic.isPretending()) {
                if (ghost != null) ghost.leave();
                entry.setValue(null);
                if (gone) all.remove();
                continue;
            }
            if (ghost == null || ghost.isRemoved()) {
                ghost = new Ghost(mimic);
                ghost.follow();
                ((ClientLevel) mimic.level()).addEntity(ghost);
                entry.setValue(ghost);
            }
            ghost.follow();
            ghost.showOnJourneyMap();
        }
    }

    private static void onRender(RenderPlayerEvent.Pre event) {
        if (event.getEntity() instanceof Ghost) event.setCanceled(true);
    }

    private static class Ghost extends RemotePlayer {
        protected final MimicEntity mimic;
        @Nullable private Marker marker;

        /** The profile of the friend, because JourneyMap loads the face with it. The entity needs an id of its own: the real one may be loaded too. */
        private Ghost(MimicEntity mimic) {
            super((ClientLevel) mimic.level(), new GameProfile(mimic.getFriend() == null ? UUID.randomUUID() : mimic.getFriend(), mimic.getName().getString()));
            this.setUUID(UUID.randomUUID());
            this.mimic = mimic;
            this.setId(nextId++);
        }

        private void showOnJourneyMap() {
            if (this.mimic.getFriend() == null) return;
            if (this.marker == null) this.marker = new Marker(this.mimic);
            this.marker.follow();
            JourneyMapRadar.replace(this.mimic.getFriend(), this.marker);
        }

        private void leave() {
            if (this.marker != null && this.mimic.getFriend() != null) JourneyMapRadar.restore(this.mimic.getFriend(), this.marker);
            this.discard();
        }

        protected void follow() {
            this.setPos(this.mimic.position());
            this.setYRot(this.mimic.getYRot());
            this.setXRot(this.mimic.getXRot());
            this.xo = this.mimic.xo;
            this.yo = this.mimic.yo;
            this.zo = this.mimic.zo;
            this.xOld = this.mimic.xOld;
            this.yOld = this.mimic.yOld;
            this.zOld = this.mimic.zOld;
            this.yRotO = this.mimic.yRotO;
            this.xRotO = this.mimic.xRotO;
            this.yBodyRot = this.mimic.yBodyRot;
            this.yBodyRotO = this.mimic.yBodyRotO;
            this.yHeadRot = this.mimic.yHeadRot;
            this.yHeadRotO = this.mimic.yHeadRotO;
            this.setPose(this.mimic.getPose());
            this.setShiftKeyDown(this.mimic.isCrouching());
        }

        @Override
        public PlayerSkin getSkin() {
            return MimicRenderer.skin(this.mimic);
        }

        /** Everything comes from the False Friend. */
        @Override
        public void tick() {}

        /** Hits have to reach the False Friend. */
        @Override
        public boolean isPickable() {
            return false;
        }

        @Override
        public boolean isPushable() {
            return false;
        }

        @Override
        public boolean isAttackable() {
            return false;
        }
    }

    /** Never in the world. JourneyMap writes the real place of the friend into it, and that must not work. */
    private static final class Marker extends Ghost {
        private Marker(MimicEntity mimic) {
            super(mimic);
        }

        @Override
        public void setPos(double x, double y, double z) {
            // Null while the constructor of the player runs.
            if (this.mimic == null) super.setPos(x, y, z);
            else super.setPos(this.mimic.getX(), this.mimic.getY(), this.mimic.getZ());
        }
    }

    private MapGhosts() {}
}
