package org.bukkit.craftbukkit.v1_12_R1.inventory;

import net.minecraft.server.v1_12_R1.ItemStack;

public class CraftItemStack {
    public static native ItemStack asNMSCopy(org.bukkit.inventory.ItemStack item);
    public static native org.bukkit.inventory.ItemStack asBukkitCopy(ItemStack item);
}
