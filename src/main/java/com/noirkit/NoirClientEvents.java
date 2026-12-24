package com.noirkit;

import com.mojang.blaze3d.platform.InputConstants;
import com.noirkit.NoirWorldData.AtmosZone;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public class NoirClientEvents {
    private static final KeyMapping NOTE_KEY = new KeyMapping("key.noirkit.notebook", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.noirkit");
    private static final List<AtmosZone> ZONES = new ArrayList<>();
    private static final List<BlockPos> CLUES = new ArrayList<>();
    private static float fogBlend = 0F, curFog = 48F, curR = 0.2F, curG = 0.22F, curB = 0.28F;
    private static String activeZoneId = "";
    private static SoundInstance zoneSound;

    public static void syncZones(CompoundTag t) {
        ZONES.clear(); ListTag l = t.getList("Zones", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) ZONES.add(AtmosZone.load(l.getCompound(i)));
    }
    public static void syncClues(CompoundTag t) {
        CLUES.clear(); ListTag l = t.getList("Clues", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) CLUES.add(BlockPos.of(l.getCompound(i).getLong("Pos")));
    }
    public static void openDice(String skill, int dc, int bonus, String sub) { Minecraft.getInstance().setScreen(new DiceCheckScreen(skill, dc, bonus, sub)); }
    public static void diceResult(int d1, int d2, boolean ok, String msg) {
        if (Minecraft.getInstance().screen instanceof DiceCheckScreen ds) ds.setResult(d1, d2, ok, msg);
    }
    public static void openNotebook(CompoundTag t) { Minecraft.getInstance().setScreen(new NotebookScreen(t)); }

    public static void playSound(String name) {
        Minecraft mc = Minecraft.getInstance(); if (mc.player == null || name == null || name.isEmpty() || name.equals("-")) return;
        String key = name.toLowerCase(Locale.ROOT).replace(".ogg", "").replaceAll("[^a-z0-9_]", "_");
        ResourceLocation rl = new ResourceLocation("inlandvoice", key);
        if (mc.getSoundManager().getSoundEvent(rl) != null)
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(rl), 1.0F, 1.0F));
    }

    @Mod.EventBusSubscriber(modid = NoirKitMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ModBus {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e) { e.register(NOTE_KEY); }
    }

    @Mod.EventBusSubscriber(modid = NoirKitMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static class ForgeBus {
        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance(); if (mc.player == null || mc.level == null) return;
            while (NOTE_KEY.consumeClick()) NoirNetwork.CH.sendToServer(new NoirNetwork.C2SRequestNotebook());

            if (mc.player.tickCount % 6 == 0 && mc.player.getMainHandItem().is(NoirKitMod.MAGNIFYING_GLASS.get())) {
                for (BlockPos p : CLUES) {
                    if (p.distSqr(mc.player.blockPosition()) < 225)
                        mc.level.addParticle(ParticleTypes.END_ROD, p.getX() + 0.5, p.getY() + 0.85, p.getZ() + 0.5, 0, 0.02, 0);
                }
            }

            String dim = mc.level.dimension().location().toString(); AtmosZone hit = null;
            for (AtmosZone z : ZONES) {
                if (!z.dimension.equals(dim)) continue;
                double dx = mc.player.getX() - z.x, dy = mc.player.getY() - z.y, dz = mc.player.getZ() - z.z;
                if (dx * dx + dy * dy + dz * dz <= z.radius * z.radius) { hit = z; break; }
            }
            if (hit != null) {
                fogBlend = Mth.lerp(0.05F, fogBlend, 1F);
                curFog = Mth.lerp(0.05F, curFog, hit.fogEnd);
                curR = Mth.lerp(0.05F, curR, hit.r); curG = Mth.lerp(0.05F, curG, hit.g); curB = Mth.lerp(0.05F, curB, hit.b);
                if (!hit.id.equals(activeZoneId)) {
                    activeZoneId = hit.id;
                    if (zoneSound != null) { mc.getSoundManager().stop(zoneSound); zoneSound = null; }
                    if (hit.sound != null && !hit.sound.isEmpty() && !hit.sound.equals("-")) {
                        String key = hit.sound.toLowerCase(Locale.ROOT).replace(".ogg", "").replaceAll("[^a-z0-9_]", "_");
                        ResourceLocation rl = new ResourceLocation("inlandvoice", key);
                        if (mc.getSoundManager().getSoundEvent(rl) != null) {
                            zoneSound = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(rl), 1.0F, 0.7F);
                            mc.getSoundManager().play(zoneSound);
                        }
                    }
                }
            } else {
                fogBlend = Mth.lerp(0.04F, fogBlend, 0F);
                if (fogBlend < 0.05F && !activeZoneId.isEmpty()) {
                    activeZoneId = "";
                    if (zoneSound != null) { mc.getSoundManager().stop(zoneSound); zoneSound = null; }
                }
            }
        }

        @SubscribeEvent
        public static void onFog(ViewportEvent.RenderFog e) {
            if (fogBlend < 0.02F) return;
            e.setNearPlaneDistance(2.0F);
            e.setFarPlaneDistance(Mth.lerp(fogBlend, e.getFarPlaneDistance(), curFog));
            e.setCanceled(true);
        }

        @SubscribeEvent
        public static void onFogColor(ViewportEvent.ComputeFogColor e) {
            if (fogBlend < 0.02F) return;
            e.setRed(Mth.lerp(fogBlend, e.getRed(), curR));
            e.setGreen(Mth.lerp(fogBlend, e.getGreen(), curG));
            e.setBlue(Mth.lerp(fogBlend, e.getBlue(), curB));
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
            ZONES.clear(); CLUES.clear(); fogBlend = 0F; activeZoneId = ""; zoneSound = null;
        }
    }
}
