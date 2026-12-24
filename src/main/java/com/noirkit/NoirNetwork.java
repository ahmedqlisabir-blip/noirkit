package com.noirkit;

import com.noirkit.NoirWorldData.ClueSpot;
import com.noirkit.NoirWorldData.LockedDoor;
import com.noirkit.NoirWorldData.PlayerJournal;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Supplier;

public class NoirNetwork {
    private static final String PROTO = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(NoirKitMod.MODID, "main"), () -> PROTO, PROTO::equals, PROTO::equals);

    public static class PendingCheck {
        public int kind, dc, bonus, npcEntityId;
        public String skill, subtitle, clueId, dim, winNode, failNode, winText, failText;
        public BlockPos doorPos;
        public boolean rolled = false, success = false;
    }

    private static final Map<UUID, PendingCheck> PENDING = new HashMap<>();
    private static final Map<UUID, Long> LOCK_COOLDOWN = new HashMap<>();

    public static void register() {
        int id = 0;
        CH.registerMessage(id++, S2COpenDice.class, S2COpenDice::enc, S2COpenDice::dec, S2COpenDice::handle);
        CH.registerMessage(id++, S2CDiceResult.class, S2CDiceResult::enc, S2CDiceResult::dec, S2CDiceResult::handle);
        CH.registerMessage(id++, S2COpenNotebook.class, S2COpenNotebook::enc, S2COpenNotebook::dec, S2COpenNotebook::handle);
        CH.registerMessage(id++, S2CSyncZones.class, S2CSyncZones::enc, S2CSyncZones::dec, S2CSyncZones::handle);
        CH.registerMessage(id++, S2CSyncClues.class, S2CSyncClues::enc, S2CSyncClues::dec, S2CSyncClues::handle);
        CH.registerMessage(id++, S2CPlayVoice.class, S2CPlayVoice::enc, S2CPlayVoice::dec, S2CPlayVoice::handle);
        CH.registerMessage(id++, C2SRollDice.class, (m, b) -> {}, C2SRollDice::dec, C2SRollDice::handle);
        CH.registerMessage(id++, C2SDiceDone.class, (m, b) -> {}, C2SDiceDone::dec, C2SDiceDone::handle);
        CH.registerMessage(id++, C2SRequestNotebook.class, (m, b) -> {}, C2SRequestNotebook::dec, C2SRequestNotebook::handle);
        CH.registerMessage(id++, C2SSaveNotes.class, C2SSaveNotes::enc, C2SSaveNotes::dec, C2SSaveNotes::handle);
    }

    public static void toPlayer(ServerPlayer sp, Object msg) { CH.send(PacketDistributor.PLAYER.with(() -> sp), msg); }
    public static boolean onCooldown(UUID id) { return System.currentTimeMillis() < LOCK_COOLDOWN.getOrDefault(id, 0L); }

    public static void syncAll(ServerPlayer sp) {
        if (!(sp.level() instanceof ServerLevel sl)) return;
        NoirWorldData wd = NoirWorldData.get(sl);
        toPlayer(sp, new S2CSyncZones(wd.buildZonesTag()));
        toPlayer(sp, new S2CSyncClues(wd.buildCluePositionsTag(sl.dimension().location().toString())));
    }

    public static void startDoorCheck(ServerPlayer sp, LockedDoor ld, String dim) {
        PendingCheck pc = new PendingCheck();
        pc.kind = 0; pc.skill = "ТЕХНИКА"; pc.subtitle = "Взлом: " + ld.label;
        pc.dc = ld.lockpickDc; pc.bonus = 0; pc.doorPos = ld.pos; pc.dim = dim;
        PENDING.put(sp.getUUID(), pc); toPlayer(sp, new S2COpenDice(pc.skill, pc.dc, pc.bonus, pc.subtitle));
    }

    public static void startClueCheck(ServerPlayer sp, ClueSpot cs) {
        PendingCheck pc = new PendingCheck();
        pc.kind = 1; pc.skill = "ВОСПРИЯТИЕ"; pc.subtitle = "Осмотр: " + cs.title;
        pc.dc = cs.dc; pc.bonus = 0; pc.clueId = cs.id;
        PENDING.put(sp.getUUID(), pc); toPlayer(sp, new S2COpenDice(pc.skill, pc.dc, pc.bonus, pc.subtitle));
    }

    public static void startCmdCheck(ServerPlayer sp, String skill, int dc, int bonus, String win, String fail) {
        PendingCheck pc = new PendingCheck();
        pc.kind = 3; pc.skill = skill.toUpperCase(Locale.ROOT); pc.subtitle = "Проверка навыка";
        pc.dc = dc; pc.bonus = bonus; pc.winText = win; pc.failText = fail;
        PENDING.put(sp.getUUID(), pc); toPlayer(sp, new S2COpenDice(pc.skill, pc.dc, pc.bonus, pc.subtitle));
    }

    public static void openNpcDiceCheck(ServerPlayer sp, int npcEntityId, String skill, int dc, int bonus, String winNode, String failNode) {
        PendingCheck pc = new PendingCheck();
        pc.kind = 2; pc.skill = skill.toUpperCase(Locale.ROOT); pc.subtitle = "Проверка в диалоге";
        pc.dc = dc; pc.bonus = bonus; pc.npcEntityId = npcEntityId; pc.winNode = winNode; pc.failNode = failNode;
        PENDING.put(sp.getUUID(), pc); toPlayer(sp, new S2COpenDice(pc.skill, pc.dc, pc.bonus, pc.subtitle));
    }

    public static void revealClue(ServerPlayer sp, ClueSpot cs) {
        if (!(sp.level() instanceof ServerLevel sl)) return;
        NoirWorldData wd = NoirWorldData.get(sl); PlayerJournal pj = wd.journal(sp.getUUID());
        if (!pj.foundClues.contains(cs.id)) { pj.foundClues.add(cs.id); wd.setDirty(); }
        if (cs.sound != null && !cs.sound.isEmpty() && !cs.sound.equals("-")) toPlayer(sp, new S2CPlayVoice(cs.sound));
        sp.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.2F);
        sp.sendSystemMessage(Component.literal("──────────────────────────────").withStyle(Style.EMPTY.withColor(0x4A3F5C)));
        sp.sendSystemMessage(Component.literal("УЛИКА НАЙДЕНА ").withStyle(Style.EMPTY.withColor(0xD9A648).withBold(true))
                .append(Component.literal("[" + cs.title + "]").withStyle(Style.EMPTY.withColor(0x74B3C7).withBold(false))));
        sp.sendSystemMessage(Component.literal("«" + cs.text + "»").withStyle(Style.EMPTY.withColor(0xEAE0CE).withItalic(true)));
        sp.sendSystemMessage(Component.literal("──────────────────────────────").withStyle(Style.EMPTY.withColor(0x4A3F5C)));
    }

    private static boolean consumeLockpick(ServerPlayer sp) {
        for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
            ItemStack s = sp.getInventory().getItem(i);
            if (s.is(NoirKitMod.LOCKPICK.get())) { s.shrink(1); sp.getInventory().setChanged(); return true; }
        }
        return false;
    }

    private static void handleRoll(ServerPlayer sp) {
        PendingCheck pc = PENDING.get(sp.getUUID());
        if (pc == null || pc.rolled || !(sp.level() instanceof ServerLevel sl)) return;
        int d1 = 1 + sp.getRandom().nextInt(6), d2 = 1 + sp.getRandom().nextInt(6);
        boolean ok = (d1 == 6 && d2 == 6) || (!(d1 == 1 && d2 == 1) && d1 + d2 + pc.bonus >= pc.dc);
        pc.rolled = true; pc.success = ok;

        NoirWorldData wd = NoirWorldData.get(sl); PlayerJournal pj = wd.journal(sp.getUUID());
        if (ok) pj.checksWon++; else pj.checksLost++;
        wd.setDirty();

        String msg;
        if (pc.kind == 0) {
            if (ok) {
                wd.removeDoor(pc.dim, pc.doorPos); pj.doorsPicked++; wd.setDirty();
                BlockState st = sl.getBlockState(pc.doorPos);
                if (st.hasProperty(DoorBlock.OPEN)) sl.setBlock(pc.doorPos, st.setValue(DoorBlock.OPEN, true), 10);
                sl.playSound(null, pc.doorPos, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 0.9F, 1.0F);
                msg = "Щёлк! Замок поддался!";
            } else {
                consumeLockpick(sp); LOCK_COOLDOWN.put(sp.getUUID(), System.currentTimeMillis() + 5000L);
                sl.playSound(null, pc.doorPos, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.9F, 0.9F);
                msg = "Отмычка сломалась! Подожди 5 сек.";
            }
        } else if (pc.kind == 1) msg = ok ? "Ты заметил важную деталь!" : "Взгляд скользнул мимо...";
        else if (pc.kind == 3) msg = ok ? pc.winText : pc.failText;
        else msg = ok ? "Убедительно! Продолжаем..." : "Кажется, не вышло...";
        toPlayer(sp, new S2CDiceResult(d1, d2, pc.bonus, pc.dc, ok, msg));
    }

    private static void handleDone(ServerPlayer sp) {
        PendingCheck pc = PENDING.remove(sp.getUUID());
        if (pc == null || !(sp.level() instanceof ServerLevel sl)) return;
        if (pc.kind == 1 && pc.success) {
            ClueSpot cs = NoirWorldData.get(sl).clues.get(pc.clueId); if (cs != null) revealClue(sp, cs);
        } else if (pc.kind == 2) {
            String next = pc.success ? pc.winNode : pc.failNode;
            if (next != null && !next.isEmpty()) {
                try {
                    Class<?> cls = Class.forName("com.customnpcstudio.network.ModNetwork");
                    Method m = cls.getMethod("openDialogueById", ServerPlayer.class, int.class, String.class);
                    m.invoke(null, sp, pc.npcEntityId, next);
                } catch (Exception ignored) {}
            }
        } else if (pc.kind == 3) {
            sp.sendSystemMessage(Component.literal((pc.success ? "§a[Успех] §f" : "§c[Провал] §f") + (pc.success ? pc.winText : pc.failText)));
        }
    }

    public record S2COpenDice(String skill, int dc, int bonus, String sub) {
        static void enc(S2COpenDice m, FriendlyByteBuf b) { b.writeUtf(m.skill); b.writeInt(m.dc); b.writeInt(m.bonus); b.writeUtf(m.sub); }
        static S2COpenDice dec(FriendlyByteBuf b) { return new S2COpenDice(b.readUtf(), b.readInt(), b.readInt(), b.readUtf()); }
        static void handle(S2COpenDice m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NoirClientEvents.openDice(m.skill, m.dc, m.bonus, m.sub)));
            c.get().setPacketHandled(true);
        }
    }
    public record S2CDiceResult(int d1, int d2, int bonus, int dc, boolean ok, String msg) {
        static void enc(S2CDiceResult m, FriendlyByteBuf b) { b.writeInt(m.d1); b.writeInt(m.d2); b.writeInt(m.bonus); b.writeInt(m.dc); b.writeBoolean(m.ok); b.writeUtf(m.msg); }
        static S2CDiceResult dec(FriendlyByteBuf b) { return new S2CDiceResult(b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readBoolean(), b.readUtf()); }
        static void handle(S2CDiceResult m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NoirClientEvents.diceResult(m.d1, m.d2, m.ok, m.msg)));
            c.get().setPacketHandled(true);
        }
    }
    public record S2COpenNotebook(CompoundTag data) {
        static void enc(S2COpenNotebook m, FriendlyByteBuf b) { b.writeNbt(m.data); }
        static S2COpenNotebook dec(FriendlyByteBuf b) { return new S2COpenNotebook(b.readNbt()); }
        static void handle(S2COpenNotebook m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NoirClientEvents.openNotebook(m.data)));
            c.get().setPacketHandled(true);
        }
    }
    public record S2CSyncZones(CompoundTag data) {
        static void enc(S2CSyncZones m, FriendlyByteBuf b) { b.writeNbt(m.data); }
        static S2CSyncZones dec(FriendlyByteBuf b) { return new S2CSyncZones(b.readNbt()); }
        static void handle(S2CSyncZones m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NoirClientEvents.syncZones(m.data)));
            c.get().setPacketHandled(true);
        }
    }
    public record S2CSyncClues(CompoundTag data) {
        static void enc(S2CSyncClues m, FriendlyByteBuf b) { b.writeNbt(m.data); }
        static S2CSyncClues dec(FriendlyByteBuf b) { return new S2CSyncClues(b.readNbt()); }
        static void handle(S2CSyncClues m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NoirClientEvents.syncClues(m.data)));
            c.get().setPacketHandled(true);
        }
    }
    public record S2CPlayVoice(String sound) {
        static void enc(S2CPlayVoice m, FriendlyByteBuf b) { b.writeUtf(m.sound); }
        static S2CPlayVoice dec(FriendlyByteBuf b) { return new S2CPlayVoice(b.readUtf()); }
        static void handle(S2CPlayVoice m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NoirClientEvents.playSound(m.sound)));
            c.get().setPacketHandled(true);
        }
    }
    public record C2SRollDice() {
        static C2SRollDice dec(FriendlyByteBuf b) { return new C2SRollDice(); }
        static void handle(C2SRollDice m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> { if (c.get().getSender() != null) handleRoll(c.get().getSender()); });
            c.get().setPacketHandled(true);
        }
    }
    public record C2SDiceDone() {
        static C2SDiceDone dec(FriendlyByteBuf b) { return new C2SDiceDone(); }
        static void handle(C2SDiceDone m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> { if (c.get().getSender() != null) handleDone(c.get().getSender()); });
            c.get().setPacketHandled(true);
        }
    }
    public record C2SRequestNotebook() {
        static C2SRequestNotebook dec(FriendlyByteBuf b) { return new C2SRequestNotebook(); }
        static void handle(C2SRequestNotebook m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> {
                ServerPlayer sp = c.get().getSender();
                if (sp != null && sp.level() instanceof ServerLevel sl)
                    toPlayer(sp, new S2COpenNotebook(NoirWorldData.get(sl).buildNotebookTag(sp.getUUID())));
            });
            c.get().setPacketHandled(true);
        }
    }
    public record C2SSaveNotes(String notes) {
        static void enc(C2SSaveNotes m, FriendlyByteBuf b) { b.writeUtf(m.notes, 2000); }
        static C2SSaveNotes dec(FriendlyByteBuf b) { return new C2SSaveNotes(b.readUtf(2000)); }
        static void handle(C2SSaveNotes m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> {
                ServerPlayer sp = c.get().getSender();
                if (sp != null && sp.level() instanceof ServerLevel sl) {
                    NoirWorldData wd = NoirWorldData.get(sl); wd.journal(sp.getUUID()).notes = m.notes; wd.setDirty();
                }
            });
            c.get().setPacketHandled(true);
        }
    }
}
