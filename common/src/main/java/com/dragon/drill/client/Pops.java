package com.dragon.drill.client;

import com.dragon.drill.network.EffectBatchPacket;
import com.dragon.drill.network.EffectBatchPacket.Effect;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** The numbers that pop out of the blocks. Client only. */
public final class Pops {
    private static final class Pop {
        double x, y, z;
        String text;
        int color;
        float scale;
        int age, life;
        boolean shake, rainbow;
        float rise;
    }

    private static final List<Pop> POPS = new ArrayList<>();
    private static final RandomSource RND = RandomSource.create();

    private Pops() {}

    public static void clear() {
        POPS.clear();
    }

    private static int maxPops() {
        return switch (ClientConfig.effectIntensity) {
            case 0 -> 8;
            case 1 -> 25;
            case 3 -> 160;
            default -> 80;
        };
    }

    public static void add(Effect e, boolean mine) {
        byte k = e.kind();
        boolean jackpot = k == EffectBatchPacket.DIAMOND || k == EffectBatchPacket.VOID || k == EffectBatchPacket.ANCHOR;
        if (ClientConfig.effectIntensity == 0 && !jackpot) return;
        Pop p = new Pop();
        BlockPos b = BlockPos.of(e.pos());
        p.x = b.getX() + 0.5 + (RND.nextDouble() - 0.5) * 0.6;
        p.y = b.getY() + 0.6 + RND.nextDouble() * 0.3;
        p.z = b.getZ() + 0.5 + (RND.nextDouble() - 0.5) * 0.6;
        String num = e.amount().format();
        // size: compared with what one of your swings is usually worth
        double rel = e.amount().log10() - ClientState.logPerSwing();
        float size = (float) Mth.clamp(1 + 0.18 * rel, 0.6, 2.2);
        p.rise = 0.045f;
        switch (k) {
            case EffectBatchPacket.DAMAGE -> { p.text = num; p.color = 0xC8C8C8; size = 0.7f; p.life = 14; p.rise = 0.02f; }
            case EffectBatchPacket.CRIT -> { p.text = "+" + num + "!"; p.color = 0xFFD23F; size *= 1.35f; p.life = 24; p.shake = true; }
            case EffectBatchPacket.SUPER -> { p.text = "+" + num + "!!"; p.color = 0xFF4040; size *= 1.8f; p.life = 30; p.shake = true; }
            case EffectBatchPacket.GOLD -> { p.text = "+" + num; p.color = 0xFFAA00; size *= 1.4f; p.life = 26; }
            case EffectBatchPacket.DIAMOND -> { p.text = "+" + num; p.color = 0x55FFFF; size = 2.6f; p.life = 60; p.rise = 0.03f; }
            case EffectBatchPacket.VOID -> { p.text = "+" + num; p.rainbow = true; size = 3.4f; p.life = 80; p.rise = 0.025f; }
            case EffectBatchPacket.CHAIN -> { p.text = "+" + num; p.color = 0xC08CFF; size *= 0.9f; p.life = 18; }
            case EffectBatchPacket.DRILL -> { p.text = "+" + num; p.color = 0x8A8A8A; size = 0.6f; p.life = 14; }
            case EffectBatchPacket.MORE -> { p.text = "+" + num + "…"; p.color = 0xFFFFFF; size *= 1.2f; p.life = 24; }
            case EffectBatchPacket.WEAK -> { p.text = "WEAK! +" + num; p.color = 0xFFF04A; size = Math.max(size, 1.6f) * 1.3f; p.life = 32; p.shake = true; }
            case EffectBatchPacket.ANCHOR -> { p.text = "+" + num; p.color = 0x40E0D0; size = 2.2f; p.life = 40; }
            case EffectBatchPacket.CORE -> { p.text = "+" + num; p.color = 0x7FDBFF; size *= 1.5f; p.life = 30; p.shake = true; }
            case EffectBatchPacket.TRIPLE -> { p.text = "+" + num + " ×3!!!"; p.color = 0xFF6060; size *= 1.9f; p.life = 32; p.shake = true; }
            default -> { p.text = "+" + num; p.color = mine ? 0xFFFFFF : 0x9FB7FF; p.life = 20; }
        }
        if (!mine && !jackpot) size *= 0.75f;
        if (mine && ClientState.has(com.dragon.drill.game.skill.Relic.X02)) size *= 1.2f;
        if (ClientConfig.effectIntensity <= 1) p.shake = false;
        p.scale = size;
        POPS.add(p);
        while (POPS.size() > maxPops()) POPS.remove(0);
    }

    public static void tick() {
        for (Iterator<Pop> it = POPS.iterator(); it.hasNext(); ) {
            Pop p = it.next();
            if (++p.age > p.life) it.remove();
        }
    }

    /** poseStack: the level's (camera rotation already in it). */
    public static void render(PoseStack ps, Camera camera, float partialTick) {
        if (POPS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Vec3 c = camera.getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        for (Pop p : POPS) {
            float t = p.age + partialTick;
            float pop = t < 4 ? 1.7f - 0.175f * t : 1f;                  // pops in big, settles
            float fade = t > p.life * 0.6f ? 1 - (t - p.life * 0.6f) / (p.life * 0.4f) : 1;
            int alpha = Mth.clamp((int) (fade * 255), 8, 255);
            double sx = p.shake ? Math.sin(t * 2.7) * 0.06 : 0;
            ps.pushPose();
            ps.translate(p.x + sx - c.x, p.y + t * p.rise - c.y, p.z - c.z);
            ps.mulPose(camera.rotation());
            float s = 0.025f * p.scale * pop;
            ps.scale(-s, -s, s);
            Matrix4f m = ps.last().pose();
            float x = -font.width(p.text) / 2f;
            int color = p.rainbow ? Mth.hsvToRgb((DrillClient.ticks + t) % 40 / 40f, 0.6f, 1f) : p.color;
            font.drawInBatch(p.text, x + 1, 1, (alpha << 24), false, m, buf, Font.DisplayMode.SEE_THROUGH, 0,
                    LightTexture.FULL_BRIGHT);
            ps.translate(0, 0, -0.01f);
            font.drawInBatch(p.text, x, 0, (alpha << 24) | (color & 0xFFFFFF), false, ps.last().pose(), buf,
                    Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
            ps.popPose();
        }
        buf.endBatch();
    }
}
