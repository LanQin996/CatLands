/*
 * Minecraft Forge
 * Copyright (c) 2016-2020.
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation version 2.1
 * of the License.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301  USA
 */

package net.minecraftforge.items;

import catserver.server.inventory.CatInventoryUtils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDropper;
import net.minecraft.block.BlockHopper;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.IHopper;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.apache.commons.lang3.tuple.Pair;
import org.bukkit.craftbukkit.v1_12_R1.inventory.CraftItemStack;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;

import catserver.server.inventory.CatCustomInventory;
import org.bukkit.inventory.InventoryHolder;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class VanillaInventoryCodeHooks
{
    /**
     * Copied from TileEntityHopper#captureDroppedItems and added capability support
     * @return Null if we did nothing {no IItemHandler}, True if we moved an item, False if we moved no items
     */
    @Nullable
    public static Boolean extractHook(IHopper dest)
    {
        Pair<IItemHandler, Object> itemHandlerResult = getItemHandler(dest, EnumFacing.UP);
        if (itemHandlerResult == null)
            return null;

        if (itemHandlerResult.getValue() instanceof IInventory) return null; // CatServer - handle in vanilla

        IItemHandler handler = itemHandlerResult.getKey();

        for (int i = 0; i < handler.getSlots(); i++)
        {
            ItemStack extractItem = handler.extractItem(i, 1, true);
            if (!extractItem.isEmpty())
            {
                for (int j = 0; j < dest.getSizeInventory(); j++)
                {
                    ItemStack destStack = dest.getStackInSlot(j);
                    if (dest.isItemValidForSlot(j, extractItem) && (destStack.isEmpty() || destStack.getCount() < destStack.getMaxStackSize() && destStack.getCount() < dest.getInventoryStackLimit() && ItemHandlerHelper.canItemStacksStack(extractItem, destStack)))
                    {
                        extractItem = handler.extractItem(i, 1, false);
                        if (destStack.isEmpty())
                            dest.setInventorySlotContents(j, extractItem);
                        else
                        {
                            destStack.grow(1);
                            dest.setInventorySlotContents(j, destStack);
                        }
                        dest.markDirty();
                        return true;
                    }
                }
            }
        }

        return false;
    }

    /**
     * Copied from BlockDropper#dispense and added capability support
     */
    public static boolean dropperInsertHook(World world, BlockPos pos, TileEntityDispenser dropper, int slot, @Nonnull ItemStack stack)
    {
        EnumFacing enumfacing = world.getBlockState(pos).getValue(BlockDropper.FACING);
        BlockPos blockpos = pos.offset(enumfacing);
        Pair<IItemHandler, Object> destinationResult = getItemHandler(world, (double) blockpos.getX(), (double) blockpos.getY(), (double) blockpos.getZ(), enumfacing.getOpposite());
        if (destinationResult == null) return true;
        pushToHandler(dropper, slot, stack, 1, destinationResult, true);
        return false; // A capability handled this dropper action; do not dispense the same item again.
    }

    /** Copied from TileEntityHopper#transferItemsOut and added capability support. */
    public static boolean insertHook(TileEntityHopper hopper)
    {
        EnumFacing hopperFacing = BlockHopper.getFacing(hopper.getBlockMetadata());
        Pair<IItemHandler, Object> destination = getItemHandler(hopper, hopperFacing);
        if (destination == null || isFull(destination.getKey())) return false;

        boolean foundItem = false;
        for (int i = 0; i < hopper.getSizeInventory(); ++i) {
            ItemStack stack = hopper.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            foundItem = true;
            if (pushToHandler(hopper, i, stack, hopper.world.spigotConfig.hopperAmount, destination, !TileEntityHopper.skipHopperEvents)) return true;
        }
        if (foundItem) hopper.setTransferCooldown(hopper.getWorld().spigotConfig.hopperTransfer);
        return false;
    }

    /** True also means cancelled: the caller must not retry a vetoed transfer through vanilla. */
    private static <T extends TileEntity & IInventory> boolean pushToHandler(T source, int slot, ItemStack stack, int limit,
            Pair<IItemHandler, Object> destination, boolean notifyPlugins)
    {
        IItemHandler handler = destination.getKey();
        Object target = destination.getValue();
        ItemStack offered = stack.copy();
        offered.setCount(Math.min(limit, offered.getCount()));
        if (offered.isEmpty()) return true;
        boolean replaced = false;
        if (notifyPlugins) {
            InventoryHolder owner = target instanceof TileEntity tile ? CatInventoryUtils.getOwner(tile) : null;
            Inventory inventory = owner != null ? owner.getInventory() : CatCustomInventory.getInventoryFromForge(handler);
            if (inventory != null) {
                // The source is still intact on cancellation or exception. Do not overwrite direct plugin edits.
                ItemStack before = stack.copy();
                InventoryMoveItemEvent event = new InventoryMoveItemEvent(CatInventoryUtils.getBukkitInventory(source),
                        CraftItemStack.asCraftMirror(offered.copy()), inventory, true);
                source.getWorld().getServer().getPluginManager().callEvent(event);
                if (event.isCancelled() || !ItemStack.areItemStacksEqual(before, source.getStackInSlot(slot))) return true;
                if (event.isCallSetItem) {
                    ItemStack changed = CraftItemStack.asNMSCopy(event.getRawItem());
                    replaced = !ItemStack.areItemStacksEqual(offered, changed);
                    if (replaced) offered = changed;
                }
            }
        }

        boolean wasEmpty = target instanceof TileEntityHopper && isEmpty(handler);
        boolean transferred = false;
        for (int i = 0; i < handler.getSlots() && !offered.isEmpty(); i++) {
            int count = offered.getCount();
            if (handler.insertItem(i, offered, true).getCount() >= count) continue;
            // Commit only what the real handler accepted, including partial stacks across multiple slots.
            offered = handler.insertItem(i, offered, false);
            int accepted = count - offered.getCount();
            if (accepted <= 0) continue;
            transferred = true;
            // InventoryMoveItemEvent.setItem with a different stack leaves the source unchanged by contract.
            if (!replaced) source.decrStackSize(slot, accepted);
        }
        if (transferred) {
            if (!replaced) source.markDirty();
            if (target instanceof TileEntity tile) tile.markDirty();
            if (wasEmpty && target instanceof TileEntityHopper hopper && !hopper.mayTransfer()) {
                int offset = source instanceof TileEntityHopper upstream && hopper.getLastUpdateTime() >= upstream.getLastUpdateTime() ? 1 : 0;
                hopper.setTransferCooldown(8 - offset);
            }
        }
        return transferred || replaced;
    }

    @Nullable
    private static Pair<IItemHandler, Object> getItemHandler(IHopper hopper, EnumFacing hopperFacing)
    {
        double x = hopper.getXPos() + (double) hopperFacing.getXOffset();
        double y = hopper.getYPos() + (double) hopperFacing.getYOffset();
        double z = hopper.getZPos() + (double) hopperFacing.getZOffset();
        return getItemHandler(hopper.getWorld(), x, y, z, hopperFacing.getOpposite());
    }

    private static boolean isFull(IItemHandler itemHandler)
    {
        for (int slot = 0; slot < itemHandler.getSlots(); slot++)
        {
            ItemStack stackInSlot = itemHandler.getStackInSlot(slot);
            if (stackInSlot.isEmpty() || stackInSlot.getCount() != stackInSlot.getMaxStackSize())
            {
                return false;
            }
        }
        return true;
    }

    private static boolean isEmpty(IItemHandler itemHandler)
    {
        for (int slot = 0; slot < itemHandler.getSlots(); slot++)
        {
            ItemStack stackInSlot = itemHandler.getStackInSlot(slot);
            if (stackInSlot.getCount() > 0)
            {
                return false;
            }
        }
        return true;
    }

    @Nullable
    public static Pair<IItemHandler, Object> getItemHandler(World worldIn, double x, double y, double z, final EnumFacing side)
    {
        Pair<IItemHandler, Object> destination = null;
        int i = MathHelper.floor(x);
        int j = MathHelper.floor(y);
        int k = MathHelper.floor(z);
        BlockPos blockpos = new BlockPos(i, j, k);
        net.minecraft.block.state.IBlockState state = worldIn.getBlockState(blockpos);
        Block block = state.getBlock();

        if (block.hasTileEntity(state))
        {
            TileEntity tileentity = worldIn.getTileEntity(blockpos);
            if (tileentity != null)
            {
                if (tileentity.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side))
                {
                    IItemHandler capability = tileentity.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side);
                    destination = ImmutablePair.<IItemHandler, Object>of(capability, tileentity);
                }
            }
        }

        return destination;
    }
}
