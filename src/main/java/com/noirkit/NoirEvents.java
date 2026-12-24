package com.noirkit;

import com.noirkit.NoirWorldData.ClueSpot;
import com.noirkit.NoirWorldData.LockedDoor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = NoirKitMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class NoirEvents {
    private static boolean hasKey(ServerPlayer sp, String keyId) {
        for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
            ItemStack s = sp.getInventory().getItem(i);
            if (s.is(NoirKitMod.DETECTIVE_KEY.get()) && s.hasTag() && keyId.equals(s.getTag().getString("KeyId"))) return true;
        }
        return false;
    }
    private static boolean hasPick(ServerPlayer sp) {
        for (int i = 0; i < sp.getInventory().getContainerSize(); i++)
            if (sp.getInventory().getItem(i).is(NoirKitMod.LOCKPICK.get())) return true;
        return false;
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock e) {
        if (e.getLevel().isClientSide || e.getHand() != InteractionHand.MAIN_HAND || !(e.getEntity() instanceof ServerPlayer sp)) return;
        ServerLevel sl = sp.serverLevel(); String dim = sl.dimension().location().toString();
        NoirWorldData wd = NoirWorldData.get(sl);
        BlockPos raw = e.getPos(), pos = NoirCommands.normalizeDoor(sl, raw);

        if (sp.getMainHandItem().is(NoirKitMod.MAGNIFYING_GLASS.get())) {
            for (ClueSpot cs : wd.clues.values()) {
                if (cs.dimension.equals(dim) && (cs.pos.equals(raw) || cs.pos.equals(pos))) {
                    e.setCanceled(true);
                    if (cs.dc > 0 && !wd.journal(sp.getUUID()).foundClues.contains(cs.id)) NoirNetwork.startClueCheck(sp, cs);
                    else NoirNetwork.revealClue(sp, cs);
                    return;
                }
            }
        }

        LockedDoor ld = wd.getDoor(dim, pos);
        if (ld == null) return;
        e.setCanceled(true);
        if (hasKey(sp, ld.keyId)) {
            wd.removeDoor(dim, pos);
            BlockState st = sl.getBlockState(pos);
            if (st.hasProperty(DoorBlock.OPEN)) sl.setBlock(pos, st.setValue(DoorBlock.OPEN, true), 10);
            sl.playSound(null, pos, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 0.9F, 1.05F);
            sp.sendSystemMessage(Component.literal("§aЩёлк! Дверь открыта ключом."));
        } else if (ld.lockpickDc <= 0) {
            sl.playSound(null, pos, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.BLOCKS, 0.5F, 1.1F);
            sp.sendSystemMessage(Component.literal("§cЗаперто (" + ld.label + "). Открывается ТОЛЬКО ключом: §e" + ld.keyId));
        } else if (hasPick(sp)) {
            if (NoirNetwork.onCooldown(sp.getUUID())) sp.sendSystemMessage(Component.literal("§7Руки дрожат — подожди пару секунд..."));
            else NoirNetwork.startDoorCheck(sp, ld, dim);
        } else {
            sl.playSound(null, pos, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.BLOCKS, 0.5F, 1.1F);
            sp.sendSystemMessage(Component.literal("§eЗаперто (" + ld.label + "). Нужен ключ §6" + ld.keyId + "§e или §fОтмычка §7(2d6 ≥ " + ld.lockpickDc + ")"));
        }
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (!(e.getPlayer() instanceof ServerPlayer sp) || (sp.hasPermissions(2) && sp.isCreative())) return;
        ServerLevel sl = sp.serverLevel();
        if (NoirWorldData.get(sl).getDoor(sl.dimension().location().toString(), NoirCommands.normalizeDoor(sl, e.getPos())) != null) e.setCanceled(true);
    }

    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) { if (e.getEntity() instanceof ServerPlayer sp) NoirNetwork.syncAll(sp); }
    @SubscribeEvent public static void onDim(PlayerEvent.PlayerChangedDimensionEvent e) { if (e.getEntity() instanceof ServerPlayer sp) NoirNetwork.syncAll(sp); }
}
