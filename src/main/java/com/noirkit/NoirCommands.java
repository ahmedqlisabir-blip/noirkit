package com.noirkit;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.noirkit.NoirWorldData.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = NoirKitMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class NoirCommands {
    public static BlockPos normalizeDoor(ServerLevel sl, BlockPos pos) {
        BlockState st = sl.getBlockState(pos);
        if (st.getBlock() instanceof DoorBlock && st.hasProperty(DoorBlock.HALF) && st.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) return pos.below();
        return pos;
    }
    public static BlockPos lookBlock(ServerPlayer sp) {
        HitResult hr = sp.pick(6.0D, 0.0F, false);
        return (hr instanceof BlockHitResult bhr && hr.getType() == HitResult.Type.BLOCK) ? normalizeDoor(sp.serverLevel(), bhr.getBlockPos()) : null;
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("nk").requires(s -> s.hasPermission(2))
            .then(Commands.literal("lockkey").then(Commands.argument("keyId", StringArgumentType.word())
                .then(Commands.argument("label", StringArgumentType.greedyString()).executes(ctx -> {
                    ServerPlayer sp = ctx.getSource().getPlayerOrException(); BlockPos p = lookBlock(sp);
                    if (p == null) { ctx.getSource().sendFailure(Component.literal("Наведи прицел на дверь!")); return 0; }
                    LockedDoor ld = new LockedDoor(); ld.pos = p; ld.dimension = sp.level().dimension().location().toString();
                    ld.keyId = StringArgumentType.getString(ctx, "keyId"); ld.label = StringArgumentType.getString(ctx, "label"); ld.lockpickDc = 0;
                    NoirWorldData.get(sp.serverLevel()).putDoor(ld);
                    ctx.getSource().sendSuccess(() -> Component.literal("§6[Замок] ТОЛЬКО ключ '" + ld.keyId + "'"), false); return 1;
                }))))
            .then(Commands.literal("lockpick").then(Commands.argument("keyId", StringArgumentType.word())
                .then(Commands.argument("dc", IntegerArgumentType.integer(2, 14))
                .then(Commands.argument("label", StringArgumentType.greedyString()).executes(ctx -> {
                    ServerPlayer sp = ctx.getSource().getPlayerOrException(); BlockPos p = lookBlock(sp);
                    if (p == null) { ctx.getSource().sendFailure(Component.literal("Наведи прицел на дверь!")); return 0; }
                    LockedDoor ld = new LockedDoor(); ld.pos = p; ld.dimension = sp.level().dimension().location().toString();
                    ld.keyId = StringArgumentType.getString(ctx, "keyId"); ld.lockpickDc = IntegerArgumentType.getInteger(ctx, "dc");
                    ld.label = StringArgumentType.getString(ctx, "label"); NoirWorldData.get(sp.serverLevel()).putDoor(ld);
                    ctx.getSource().sendSuccess(() -> Component.literal("§e[Замок] Ключ '" + ld.keyId + "' ИЛИ отмычка (2d6>=" + ld.lockpickDc + ")"), false); return 1;
                })))))
            .then(Commands.literal("unlock").executes(ctx -> {
                ServerPlayer sp = ctx.getSource().getPlayerOrException(); BlockPos p = lookBlock(sp); if (p == null) return 0;
                NoirWorldData.get(sp.serverLevel()).removeDoor(sp.level().dimension().location().toString(), p);
                ctx.getSource().sendSuccess(() -> Component.literal("§aЗамок снят."), false); return 1;
            }))
            .then(Commands.literal("key").then(Commands.argument("keyId", StringArgumentType.word())
                .then(Commands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                    ItemStack k = NoirKitMod.createKey(StringArgumentType.getString(ctx, "keyId"), StringArgumentType.getString(ctx, "name"));
                    if (!sp.getInventory().add(k)) sp.drop(k, false); return 1;
                }))))
            .then(Commands.literal("pick").executes(ctx -> {
                ServerPlayer sp = ctx.getSource().getPlayerOrException();
                ItemStack s = new ItemStack(NoirKitMod.LOCKPICK.get(), 4); if (!sp.getInventory().add(s)) sp.drop(s, false); return 1;
            }))
            .then(Commands.literal("clue").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("dc", IntegerArgumentType.integer(0, 14))
                .then(Commands.argument("sound", StringArgumentType.word())
                .then(Commands.argument("body", StringArgumentType.greedyString()).executes(ctx -> {
                    ServerPlayer sp = ctx.getSource().getPlayerOrException(); BlockPos p = lookBlock(sp);
                    if (p == null) { ctx.getSource().sendFailure(Component.literal("Наведи на блок!")); return 0; }
                    String[] parts = StringArgumentType.getString(ctx, "body").split("\\|", 2);
                    ClueSpot cs = new ClueSpot(); cs.id = StringArgumentType.getString(ctx, "id"); cs.pos = p;
                    cs.dimension = sp.level().dimension().location().toString(); cs.dc = IntegerArgumentType.getInteger(ctx, "dc");
                    cs.sound = StringArgumentType.getString(ctx, "sound"); cs.title = parts[0].trim(); cs.text = parts.length > 1 ? parts[1].trim() : cs.title;
                    NoirWorldData wd = NoirWorldData.get(sp.serverLevel()); wd.clues.put(cs.id, cs); wd.setDirty();
                    sp.serverLevel().players().forEach(NoirNetwork::syncAll);
                    ctx.getSource().sendSuccess(() -> Component.literal("§b[Улика] " + cs.title), false); return 1;
                }))))))
            .then(Commands.literal("delclue").then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                ServerPlayer sp = ctx.getSource().getPlayerOrException(); NoirWorldData wd = NoirWorldData.get(sp.serverLevel());
                wd.clues.remove(StringArgumentType.getString(ctx, "id")); wd.setDirty();
                sp.serverLevel().players().forEach(NoirNetwork::syncAll); return 1;
            })))
            .then(Commands.literal("zone").then(Commands.argument("id", StringArgumentType.word())
                .then(Commands.argument("radius", DoubleArgumentType.doubleArg(1.0D))
                .then(Commands.argument("preset", StringArgumentType.word())
                .then(Commands.argument("sound", StringArgumentType.word()).executes(ctx -> {
                    ServerPlayer sp = ctx.getSource().getPlayerOrException(); AtmosZone z = new AtmosZone();
                    z.id = StringArgumentType.getString(ctx, "id"); z.dimension = sp.level().dimension().location().toString();
                    z.x = sp.getX(); z.y = sp.getY(); z.z = sp.getZ(); z.radius = DoubleArgumentType.getDouble(ctx, "radius");
                    z.sound = StringArgumentType.getString(ctx, "sound");
                    switch (StringArgumentType.getString(ctx, "preset").toLowerCase()) {
                        case "bar"   -> { z.fogEnd = 22F; z.r = 0.22F; z.g = 0.14F; z.b = 0.08F; }
                        case "alley" -> { z.fogEnd = 15F; z.r = 0.05F; z.g = 0.06F; z.b = 0.09F; }
                        case "pier"  -> { z.fogEnd = 26F; z.r = 0.42F; z.g = 0.48F; z.b = 0.52F; }
                        default      -> { z.fogEnd = 34F; z.r = 0.18F; z.g = 0.22F; z.b = 0.28F; }
                    }
                    NoirWorldData wd = NoirWorldData.get(sp.serverLevel()); wd.zones.put(z.id, z); wd.setDirty();
                    sp.serverLevel().players().forEach(NoirNetwork::syncAll);
                    ctx.getSource().sendSuccess(() -> Component.literal("§d[Зона] " + z.id + " сохранена!"), false); return 1;
                }))))))
            .then(Commands.literal("delzone").then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                ServerPlayer sp = ctx.getSource().getPlayerOrException(); NoirWorldData wd = NoirWorldData.get(sp.serverLevel());
                wd.zones.remove(StringArgumentType.getString(ctx, "id")); wd.setDirty();
                sp.serverLevel().players().forEach(NoirNetwork::syncAll); return 1;
            })))
            .then(Commands.literal("check").then(Commands.argument("skill", StringArgumentType.word())
                .then(Commands.argument("dc", IntegerArgumentType.integer(2, 14))
                .then(Commands.argument("bonus", IntegerArgumentType.integer(-5, 10))
                .then(Commands.argument("body", StringArgumentType.greedyString()).executes(ctx -> {
                    ServerPlayer sp = ctx.getSource().getPlayerOrException();
                    String[] parts = StringArgumentType.getString(ctx, "body").split("\\|", 2);
                    NoirNetwork.startCmdCheck(sp, StringArgumentType.getString(ctx, "skill"),
                            IntegerArgumentType.getInteger(ctx, "dc"), IntegerArgumentType.getInteger(ctx, "bonus"),
                            parts[0].trim(), parts.length > 1 ? parts[1].trim() : "Не вышло.");
                    return 1;
                })))))));
    }
}
