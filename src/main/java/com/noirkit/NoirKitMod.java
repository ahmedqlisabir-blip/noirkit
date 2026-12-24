package com.noirkit;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.util.List;

@Mod(NoirKitMod.MODID)
public class NoirKitMod {
    public static final String MODID = "noirkit";
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<Item> MAGNIFYING_GLASS = ITEMS.register("magnifying_glass",
            () -> new Item(new Item.Properties().stacksTo(1)) {
                @Override
                public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> tip, TooltipFlag f) {
                    tip.add(Component.literal("§bПКМ по подсвеченной точке — осмотреть улику"));
                }
            });

    public static final RegistryObject<Item> DETECTIVE_KEY = ITEMS.register("detective_key",
            () -> new Item(new Item.Properties().stacksTo(1)) {
                @Override
                public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> tip, TooltipFlag f) {
                    String kid = s.hasTag() ? s.getTag().getString("KeyId") : "";
                    if (!kid.isEmpty()) tip.add(Component.literal("§6Отпирает: §e" + kid));
                    else tip.add(Component.literal("§7Задайте через /nk key <id> <имя>"));
                }
            });

    public static final RegistryObject<Item> LOCKPICK = ITEMS.register("lockpick",
            () -> new Item(new Item.Properties().stacksTo(16)) {
                @Override
                public void appendHoverText(ItemStack s, @Nullable Level l, List<Component> tip, TooltipFlag f) {
                    tip.add(Component.literal("§7Открывает двери с взломом (бросок §e2d6§7)"));
                }
            });

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("noirkit", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.noirkit"))
            .icon(() -> new ItemStack(MAGNIFYING_GLASS.get()))
            .displayItems((p, out) -> {
                out.accept(MAGNIFYING_GLASS.get());
                out.accept(DETECTIVE_KEY.get());
                out.accept(LOCKPICK.get());
            })
            .build());

    public NoirKitMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus); TABS.register(bus);
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(NoirNetwork::register));
    }

    public static ItemStack createKey(String keyId, String displayName) {
        ItemStack s = new ItemStack(DETECTIVE_KEY.get());
        s.getOrCreateTag().putString("KeyId", keyId);
        if (!displayName.isEmpty()) s.setHoverName(Component.literal("§6" + displayName));
        return s;
    }
}
