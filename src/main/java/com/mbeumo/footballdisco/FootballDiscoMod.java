package com.mbeumo.footballdisco;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Football Disco — a Forge mod for Minecraft 1.21.11 / Forge 61.1.5.
 *
 * <p>Adds 10 decorative player-portrait blocks (pixel-art style). Right-clicking the
 * Brian Mbeumo block with an empty hand starts a single, permanent, world-wide
 * "hellish football disco" transformation (v1.1.0: frozen midnight sky, lava, a giant
 * dancing Mbeumo, a Manchester United crest and rewritten terrain).</p>
 */
@Mod(FootballDiscoMod.MODID)
public final class FootballDiscoMod {
    public static final String MODID = "footballdisco";
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MODID);

    /**
     * Music hook: points to assets/footballdisco/sounds/music/disco.ogg.
     * The file is intentionally NOT shipped: drop your own disco.ogg there to enable sound.
     */
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> DISCO_MUSIC = SOUNDS.register("disco_music",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(MODID, "disco_music")));

    /** Ordered list of the 10 players: registryName -> display name (English fallback). */
    public static final Map<String, String> PLAYERS = new LinkedHashMap<>();

    static {
        PLAYERS.put("mbeumo", "Brian Mbeumo");
        PLAYERS.put("ronaldo", "Cristiano Ronaldo");
        PLAYERS.put("messi", "Lionel Messi");
        PLAYERS.put("mbappe", "Kylian Mbappe");
        PLAYERS.put("haaland", "Erling Haaland");
        PLAYERS.put("salah", "Mohamed Salah");
        PLAYERS.put("neymar", "Neymar Jr");
        PLAYERS.put("bellingham", "Jude Bellingham");
        PLAYERS.put("vinicius", "Vinicius Jr");
        PLAYERS.put("brunof", "Bruno Fernandes");
    }

    /** Registry path of the trigger block (Brian Mbeumo). */
    public static final String MBEUMO_ID = "mbeumo";

    public static final RegistryObject<Block> MBEUMO_BLOCK;
    public static final RegistryObject<Item> MBEUMO_ITEM;
    private static final List<RegistryObject<Block>> ALL_BLOCKS = new ArrayList<>();
    private static final List<RegistryObject<Item>> ALL_ITEMS = new ArrayList<>();

    static {
        RegistryObject<PlayerPortraitBlock> mbeumo = BLOCKS.register(MBEUMO_ID,
                () -> new PlayerPortraitBlock(portraitProperties("mbeumo"), true));
        MBEUMO_BLOCK = castBlock(mbeumo);
        RegistryObject<Item> mbeumoItem = ITEMS.register(MBEUMO_ID,
                () -> new BlockItem(MBEUMO_BLOCK.get(), new Item.Properties().setId(ITEMS.key(MBEUMO_ID)).useBlockDescriptionPrefix()));
        MBEUMO_ITEM = mbeumoItem;
        ALL_BLOCKS.add(castBlock(mbeumo));
        ALL_ITEMS.add(mbeumoItem);

        for (String id : PLAYERS.keySet()) {
            if (id.equals(MBEUMO_ID)) {
                continue;
            }
            RegistryObject<PlayerPortraitBlock> block = BLOCKS.register(id,
                    () -> new PlayerPortraitBlock(portraitProperties(id), false));
            RegistryObject<Item> item = ITEMS.register(id,
                    () -> new BlockItem(block.get(), new Item.Properties().setId(ITEMS.key(id)).useBlockDescriptionPrefix()));
            ALL_BLOCKS.add(castBlock(block));
            ALL_ITEMS.add(item);
        }
    }

    private static BlockBehaviour.Properties portraitProperties(String id) {
        return BlockBehaviour.Properties.of()
                .setId(BLOCKS.key(id))
                .mapColor(MapColor.COLOR_RED)
                .strength(1.0F, 6.0F)
                .sound(net.minecraft.world.level.block.SoundType.WOOL)
                .noOcclusion()
                .lightLevel(state -> 7);
    }

    @SuppressWarnings("unchecked")
    private static RegistryObject<Block> castBlock(RegistryObject<? extends Block> object) {
        return (RegistryObject<Block>) object;
    }

    public static List<RegistryObject<Block>> allBlocks() {
        return ALL_BLOCKS;
    }

    public static List<RegistryObject<Item>> allItems() {
        return ALL_ITEMS;
    }

    public FootballDiscoMod(FMLJavaModLoadingContext context) {
        BusGroup modBus = context.getModBusGroup();

        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        SOUNDS.register(modBus);
        ModEntities.register(modBus);

        // Entity attributes for the giant (the event is fired once per entity type).
        EntityAttributeCreationEvent.BUS.addListener(event ->
                event.put(ModEntities.GIANT_MBEUMO.get(), ModEntities.createAttributes().build()));

        // Channel registration: touching the class registers the payload handler.
        DiscoNetwork.register();

        // Attach all portrait items to the vanilla "Building Blocks" creative tab.
        BuildCreativeModeTabContentsEvent.BUS.addListener(event -> {
            // Vanilla's BUILDING_BLOCKS key is private (Forge opens it via access transformer);
            // comparing the path keeps us independent of that.
            if ("building_blocks".equals(event.getTabKey().identifier().getPath())) {
                ALL_ITEMS.forEach(item -> event.accept(item.get()));
            }
        });

        // Restore the persisted "disco started" flag when a world loads.
        ServerStartingEvent.BUS.addListener(event -> {
            if (event.getServer().overworld() != null) {
                DiscoManager.onWorldLoad(event.getServer(), event.getServer().overworld());
            }
        });

        // Server tick: progress the chunk-by-chunk rewrite, lava and the forever show.
        TickEvent.ServerTickEvent.Post.BUS.addListener(event -> DiscoManager.serverTick(event.server()));

        // When a player joins, tell them the disco is still running and sync the client flag,
        // so the sky stays black for them too.
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer sp) {
                if (DiscoManager.isActive()) {
                    sp.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "§c§lАдская футбольная дискотека всё ещё идёт."));
                }
                DiscoNetwork.sendTo(sp, DiscoManager.isActive());
            }
        });

        LOGGER.info("Football Disco 1.1.0 loaded: {} portrait blocks registered", PLAYERS.size());
    }
}
