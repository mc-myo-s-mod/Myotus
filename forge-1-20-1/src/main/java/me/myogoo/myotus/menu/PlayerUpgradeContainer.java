package me.myogoo.myotus.menu;

import appeng.api.inventories.InternalInventory;
import appeng.api.implementations.menuobjects.ItemMenuHost;
import appeng.api.storage.ITerminalHost;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.config.MyotusServerConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

import java.util.regex.Pattern;

/**
 * Stores upgrade slot contents in player persistent data using a terminal-specific key.
 */
@EventBusSubscriber(modid = Myotus.MODID)
public class PlayerUpgradeContainer extends AppEngInternalInventory implements InternalInventoryHost {

    public static final int SIZE = 27;

    private static final Pattern STORAGE_KEY_PATTERN = Pattern.compile(
            "(?:item:(?:ae2wtlib:wireless_universal_terminal|[\\p{javaJavaIdentifierPart}.]+:[a-z0-9_.-]+:[a-z0-9/._-]+):"
                    + "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}"
                    + "|host:[\\p{javaJavaIdentifierPart}.]+"
                    + "|part:[\\p{javaJavaIdentifierPart}.]+:(?:[a-z0-9_.-]+:[a-z0-9/._-]+|unknown):"
                    + "-?[0-9]+,-?[0-9]+,-?[0-9]+:(?:down|up|north|south|west|east))");

    private final ServerPlayer player;
    private final String storageKey;
    private final TerminalModuleContainerManager moduleContainers =
            new TerminalModuleContainerManager(() -> this, this::saveChanges, () -> false);

    public TerminalModuleContainerManager getModuleContainerManager() {
        return moduleContainers;
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        copyUpgrades(event.getOriginal().getPersistentData(), event.getEntity().getPersistentData());
    }

    static void copyUpgrades(CompoundTag original, CompoundTag target) {
        // Root terminal data predates this handler; copy unopened terminals too, without migrating other mod data.
        for (String key : original.getAllKeys()) {
            Tag value = original.get(key);
            if (STORAGE_KEY_PATTERN.matcher(key).matches() && isUpgradeInventory(value)) {
                target.put(key, value.copy());
            }
        }
    }

    static boolean isUpgradeInventory(Tag value) {
        if (!(value instanceof ListTag items) || items.size() > SIZE) {
            return false;
        }
        for (Tag entry : items) {
            if (!(entry instanceof CompoundTag item) || !(item.get("Slot") instanceof NumericTag)
                    || !(item.get("id") instanceof StringTag)) {
                return false;
            }
            int slot = item.getInt("Slot");
            if (slot < 0 || slot >= SIZE) {
                return false;
            }
        }
        return true;
    }

    public PlayerUpgradeContainer(ServerPlayer player, String storageKey) {
        this(player, storageKey, null);
    }

    public PlayerUpgradeContainer(ServerPlayer player, ITerminalHost host) {
        this(player, TerminalUpgradeStorageKey.of(host), host);
    }

    private PlayerUpgradeContainer(ServerPlayer player, String storageKey, ITerminalHost host) {
        super(null, SIZE, 1, TerminalUpgradeSlotFilter.INSTANCE); // host=null 로 시작하여 로드 중 save 이벤트 방지
        this.player = player;
        this.storageKey = storageKey;

        if (player.getPersistentData().contains(storageKey)) {
            readFromNBT(player.getPersistentData(), storageKey);
        }

        if (host instanceof ItemMenuHost itemHost && TerminalUpgradeStorageKey.isWut(itemHost.getItemStack())) {
            WirelessTerminalUpgradeTransfer.migrate(player, itemHost.getItemStack(), storageKey, this,
                    Math.min(MyotusServerConfig.SERVER.terminalUpgradeSlots.get(), SIZE));
        }
        moduleContainers.syncWithInventory();
        setHost(this); // 로드 완료 후 호스트 등록 → 이후 변경 시 자동 저장
    }

    @Override
    public void saveChanges() {
        writeToNBT(player.getPersistentData(), storageKey);
    }

    @Override
    public void onChangeInventory(InternalInventory inv, int slot) {
        moduleContainers.syncWithInventory();
    }

    @Override
    public boolean isClientSide() {
        return false;
    }
}
