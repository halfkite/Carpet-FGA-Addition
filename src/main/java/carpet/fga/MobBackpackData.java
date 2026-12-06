package carpet.fga;

import net.minecraft.core.NonNullList;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.fixes.References;
//#if MC >= 1.21.6
//$$ import com.mojang.serialization.Codec;
//$$ import net.minecraft.world.ItemStackWithSlot;
//#endif
//#if MC >= 1.21.6
//$$ import net.minecraft.world.level.storage.ValueInput;
//$$ import net.minecraft.world.level.storage.ValueOutput;
//#else
import net.minecraft.core.HolderLookup;
//#endif

public final class MobBackpackData {
    public static final int SIZE = 8;
    private static final String NBT_KEY = "carpetFgaBackpack";

    private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    public NonNullList<ItemStack> items() {
        return items;
    }

//#if MC >= 1.21.6
//$$     public void save(ValueOutput output) {
//$$         if (isEmpty()) return;
//$$         ContainerHelper.saveAllItems(output.child(NBT_KEY), items);
//$$     }
//$$
//$$     public void load(ValueInput input) {
//$$         for (int index = 0; index < items.size(); index++) items.set(index, ItemStack.EMPTY);
//$$         // 2026-12-06T16:11+08:00 重构：兼容直接导入的裸列表，按原槽位读取已采用当前编码的物品
//$$         var stored = input.read(NBT_KEY, Codec.PASSTHROUGH);
//$$         if (stored.isEmpty()) return;
//$$         if (stored.get().asStreamOpt().isSuccess()) {
//$$             for (ItemStackWithSlot entry : input.listOrEmpty(NBT_KEY, ItemStackWithSlot.CODEC)) {
//$$                 if (entry.isValidInContainer(items.size())) items.set(entry.slot(), entry.stack());
//$$             }
//$$             return;
//$$         }
//$$         input.child(NBT_KEY).ifPresent(child -> ContainerHelper.loadAllItems(child, items));
//$$     }
//#else
    public void save(CompoundTag output, HolderLookup.Provider registry) {
        if (isEmpty()) {
            output.remove(NBT_KEY);
            return;
        }
        ListTag serialized = new ListTag();
        for (int index = 0; index < items.size(); index++) {
            ItemStack stack = items.get(index);
            if (stack.isEmpty()) continue;
            CompoundTag encoded = (CompoundTag) stack.save(registry);
            encoded.putByte("Slot", (byte) index);
            serialized.add(encoded);
        }
        output.put(NBT_KEY, serialized);
    }

    public void load(CompoundTag input, HolderLookup.Provider registry) {
        for (int index = 0; index < items.size(); index++) items.set(index, ItemStack.EMPTY);
//#if MC >= 1.21.5
//$$         ListTag serialized = input.getListOrEmpty(NBT_KEY);
//#else
        ListTag serialized = input.getList(NBT_KEY, Tag.TAG_COMPOUND);
//#endif
        for (int index = 0; index < serialized.size(); index++) {
//#if MC >= 1.21.5
//$$             CompoundTag encoded = serialized.getCompoundOrEmpty(index);
//$$             int slot = encoded.getByteOr("Slot", (byte) -1);
//#else
            CompoundTag encoded = serialized.getCompound(index);
            int slot = encoded.getByte("Slot");
//#endif
            if (slot < 0 || slot >= items.size()) continue;
//#if MC >= 1.21.5
//$$             ItemStack stack = ItemStack.parse(registry, encoded).orElse(ItemStack.EMPTY);
//#else
            ItemStack stack = ItemStack.parseOptional(registry, encoded);
//#endif
            if (!stack.isEmpty()) items.set(slot, stack);
        }
    }
//#endif

    // 2026-12-06T16:11+08:00 重构：用实体区块的真实 DataVersion 升级模组槽位中的物品组件
    // 2026-12-06T17:04+08:00 移植：按目标版原生背包格式保存，使用实体区块的源版本升级每个物品
    public static void upgradeEntity(CompoundTag entity, DataFixer fixer, int fromVersion, int toVersion) {
        Tag stored = entity.get(NBT_KEY);
        ListTag slots = null;
        if (stored instanceof ListTag list) {
            slots = list;
            //#if MC >= 1.21.6
            //$$ CompoundTag wrapper = new CompoundTag();
            //$$ wrapper.put("Items", slots);
            //$$ entity.put(NBT_KEY, wrapper);
            //#endif
        } else if (stored instanceof CompoundTag wrapper && wrapper.get("Items") instanceof ListTag list) {
            slots = list;
            //#if MC < 1.21.6
            entity.put(NBT_KEY, slots);
            //#endif
        }
        if (slots != null) {
            for (int i = 0; i < slots.size(); i++) {
                if (!(slots.get(i) instanceof CompoundTag item)) continue;
                Tag updated = fixer.update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, item),
                        fromVersion, toVersion).getValue();
                if (updated instanceof CompoundTag stack) {
                    Tag slot = item.get("Slot");
                    if (slot != null) stack.put("Slot", slot);
                    slots.set(i, stack);
                }
            }
        }
        if (entity.get("Passengers") instanceof ListTag passengers) {
            for (Tag passenger : passengers) {
                if (passenger instanceof CompoundTag child) upgradeEntity(child, fixer, fromVersion, toVersion);
            }
        }
    }

    public void dropContents(Mob mob, ServerLevel level) {
        for (int index = 0; index < items.size(); index++) {
            ItemStack stack = items.get(index);
            if (stack.isEmpty()) continue;
//#if MC >= 1.21.2
//$$             boolean spawned = mob.spawnAtLocation(level, stack.copy()) != null;
//#else
            boolean spawned = mob.spawnAtLocation(stack.copy()) != null;
//#endif
            if (spawned) items.set(index, ItemStack.EMPTY);
        }
    }

    private boolean isEmpty() {
        for (ItemStack stack : items) if (!stack.isEmpty()) return false;
        return true;
    }
}
