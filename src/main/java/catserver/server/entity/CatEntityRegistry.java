package catserver.server.entity;

import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.RegistryNamespaced;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.registries.GameData;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;

/** Bukkit/NMS lookups expose entity classes, not the Forge EntityEntry wrappers. */
public final class CatEntityRegistry extends RegistryNamespaced<ResourceLocation, Class<? extends Entity>> {
    @Override @Nullable
    public Class<? extends Entity> getObject(@Nullable ResourceLocation key) {
        if (key == null) return null;
        EntityEntry entry = GameData.getEntityRegistry().getValue(key);
        return entry == null ? super.getObject(key) : entry.getEntityClass();
    }

    @Override @Nullable
    public ResourceLocation getNameForObject(Class<? extends Entity> value) {
        EntityEntry entry = EntityRegistry.getEntry(value);
        return entry == null ? super.getNameForObject(value) : entry.getRegistryName();
    }

    @Override
    public boolean containsKey(ResourceLocation key) {
        return GameData.getEntityRegistry().containsKey(key) || super.containsKey(key);
    }

    @Override
    public int getIDForObject(@Nullable Class<? extends Entity> value) {
        if (value == null) return -1;
        EntityEntry entry = EntityRegistry.getEntry(value);
        return entry == null ? super.getIDForObject(value) : GameData.getEntityRegistry().getID(entry);
    }

    @Override @Nullable
    public Class<? extends Entity> getObjectById(int id) {
        EntityEntry entry = GameData.getEntityRegistry().getValue(id);
        return entry == null ? super.getObjectById(id) : entry.getEntityClass();
    }

    @Override
    public Set<ResourceLocation> getKeys() {
        Set<ResourceLocation> keys = new LinkedHashSet<>(GameData.getEntityRegistry().getKeys());
        keys.addAll(super.getKeys());
        return Collections.unmodifiableSet(keys);
    }

    @Override
    public Iterator<Class<? extends Entity>> iterator() {
        return getKeys().stream().map(this::getObject).iterator();
    }

    @Override @Nullable
    public Class<? extends Entity> getRandomObject(Random random) {
        var keys = getKeys();
        if (keys.isEmpty()) return null;
        return getObject(keys.stream().skip(random.nextInt(keys.size())).findFirst().orElseThrow());
    }
}
