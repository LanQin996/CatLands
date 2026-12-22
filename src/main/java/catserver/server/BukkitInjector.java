package catserver.server;

import catserver.server.entity.CraftCustomEntity;
import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.potion.Potion;
import net.minecraft.tileentity.BannerPattern;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.EnumHelper;
import org.catlands.bridge.RegistryNames;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.registries.GameData;
import java.util.Locale;
import java.util.TreeMap;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.banner.PatternType;
import org.bukkit.entity.EntityType;
import org.bukkit.potion.PotionEffectType;

import java.util.Map;

public class BukkitInjector {
    public static boolean initializedBukkit = false;

    // Forge iteration order can change across world loads. Resolve aliases in resource-key order.
    private static <T extends net.minecraftforge.registries.IForgeRegistryEntry<T>> Map<ResourceLocation, T> ordered(
            net.minecraftforge.registries.IForgeRegistry<T> registry) {
        Map<ResourceLocation, T> entries = new TreeMap<>();
        for (var entry : registry.getEntries()) {
            if (!entry.getKey().getNamespace().equals("minecraft")) entries.put(entry.getKey(), entry.getValue());
        }
        return entries;
    }

    private static String materialName(String name) {
        return RegistryNames.available(name, candidate -> Material.getItemOrBlockMaterial(candidate) != null);
    }

    public static void injectItemBukkitMaterials() {
        ordered(ForgeRegistries.ITEMS).forEach((key, item) -> {
            int id = Item.getIdFromItem(item);
            if (id < 0 || Material.getMaterial(id) != null) {
                throw new IllegalStateException("Unusable Forge item ID " + id + " for " + key);
            }
            String alias = RegistryNames.alias(key.toString());
            // Block aliases live in a separate index. Reserve the unsuffixed enum name for the item.
            String name = RegistryNames.available(alias, candidate -> Material.getMaterial(candidate) != null
                    || (Material.getBlockMaterial(candidate) != null && Material.getBlockMaterial(candidate).name().equals(candidate)));
            Material material = EnumHelper.addEnumEntry(Material.class, name,
                    new Class<?>[]{int.class, int.class, Material.MaterialType.class},
                    new Object[]{id, item.getItemStackLimit(), Material.MaterialType.MOD_ITEM});
            Material.addMaterial(material).bindForgeKey(key.toString());
        });
    }

    public static void injectBlockBukkitMaterials() {
        for (Material material : Material.values()) {
            if (material.getId() < 256) Material.addBlockMaterial(material);
        }
        ordered(ForgeRegistries.BLOCKS).forEach((key, block) -> {
            int id = Block.getIdFromBlock(block);
            if (id < 0 || Material.getBlockMaterial(id) != null) {
                throw new IllegalStateException("Unusable Forge block ID " + id + " for " + key);
            }
            String alias = RegistryNames.alias(key.toString());
            String name = materialName(ForgeRegistries.ITEMS.containsKey(key) ? alias + "_BLOCK" : alias);
            Material material = EnumHelper.addEnumEntry(Material.class, name,
                    new Class<?>[]{int.class, Material.MaterialType.class}, new Object[]{id, Material.MaterialType.MOD_BLOCK});
            Material.addBlockMaterial(material).bindForgeKey(key.toString());
        });
    }

    public static void injectBiomes() {
        for1:
        for (Map.Entry<ResourceLocation, net.minecraft.world.biome.Biome> entry : ForgeRegistries.BIOMES.getEntries()) {
            String biomeName = entry.getKey().getPath().toUpperCase(java.util.Locale.ENGLISH);
            for (Biome biome : Biome.values()) {
                if (biome.toString().equals(biomeName)) continue for1;
            }
            EnumHelper.addEnumEntry(Biome.class, biomeName, new Class[]{}, new Object[]{});
        }
    }

    public static void injectEntityType() {
        Map<String, EntityType> NAME_MAP = ReflectionHelper.getPrivateValue(EntityType.class, null, "NAME_MAP");
        Map<Short, EntityType> ID_MAP = ReflectionHelper.getPrivateValue(EntityType.class, null, "ID_MAP");

        for (Map.Entry<String, Class<? extends Entity>> entity : new TreeMap<>(EntityRegistry.entityClassMap).entrySet()) {
            String name = entity.getKey();
            var entry = EntityRegistry.getEntry(entity.getValue());
            if (entry == null) {
                CatServer.log.warn("No Forge registry entry for {} ({}); using the generic entity wrapper", name, entity.getValue());
                continue;
            }
            String entityType = name.replace("-", "_").toUpperCase(Locale.ROOT);
            int typeId = GameData.getEntityRegistry().getID(entry);
            EntityType bukkitType = EnumHelper.addEnumEntry(EntityType.class, entityType, new Class[]{String.class, Class.class, Integer.TYPE, Boolean.TYPE}, new Object[]{name, CraftCustomEntity.class, typeId, false});

            NAME_MAP.putIfAbsent(name.toLowerCase(Locale.ROOT), bukkitType);
            if (entry.getRegistryName() != null) NAME_MAP.put(entry.getRegistryName().toString(), bukkitType);
            if (typeId >= 0 && typeId <= Short.MAX_VALUE) ID_MAP.putIfAbsent((short) typeId, bukkitType);
        }
    }

    public static void registerEnchantments() {
        for (Object enchantment : Enchantment.REGISTRY) {
            org.bukkit.enchantments.Enchantment.registerEnchantment(new org.bukkit.craftbukkit.v1_12_R1.enchantments.CraftEnchantment((Enchantment) enchantment));
        }
        org.bukkit.enchantments.Enchantment.stopAcceptingRegistrations();
    }

    public static void registerPotions() {
        for (Object effect : Potion.REGISTRY) {
            PotionEffectType.registerPotionEffectType(new org.bukkit.craftbukkit.v1_12_R1.potion.CraftPotionEffectType((Potion) effect));
        }
        PotionEffectType.stopAcceptingRegistrations();
    }

    public static void registerBannerPatterns() {
        Map<String, PatternType> PATTERN_MAP = ReflectionHelper.getPrivateValue(PatternType.class, null, "byString");
        for (BannerPattern bannerPattern : BannerPattern.values()) {
            String bannerPatternName = bannerPattern.name();
            String bannerPatterKey = bannerPattern.getHashname();
            if (PatternType.getByIdentifier(bannerPatterKey) == null) {
                PatternType patternType = EnumHelper.addEnumEntry(PatternType.class, bannerPatternName, new Class[]{String.class}, new Object[]{bannerPatterKey});
                if (patternType != null) {
                    PATTERN_MAP.put(bannerPatterKey, patternType);
                }
            }
        }
    }
}
