package net.minecraft.server.v1_12_R1;

public abstract class ItemStack {
    public abstract int getCount();
    public abstract int getData();
    public abstract NBTTagCompound getTag();
    public abstract void setTag(NBTTagCompound tag);
}
