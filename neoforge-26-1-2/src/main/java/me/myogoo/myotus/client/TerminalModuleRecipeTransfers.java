package me.myogoo.myotus.client;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.AESubScreen;
import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.api.ITerminalModuleCard;
import me.myogoo.myotus.api.client.ITerminalModuleRecipeTransfer;
import me.myogoo.myotus.menu.TerminalUpgradeHelper;
import me.myogoo.myotus.util.MyoLogger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/** Explicit module routing only; callers retain all ordinary viewer transfer behavior. */
public final class TerminalModuleRecipeTransfers {
    private static final Map<Item, ITerminalModuleRecipeTransfer> TARGETS = new LinkedHashMap<>();

    private TerminalModuleRecipeTransfers() {}

    public static void register(Item card, ITerminalModuleRecipeTransfer transfer) {
        Objects.requireNonNull(card, "card");
        Objects.requireNonNull(transfer, "transfer");
        if (!(card instanceof ITerminalModuleCard)) {
            throw new IllegalArgumentException("Recipe transfer targets require an ITerminalModuleCard item");
        }
        if (TARGETS.putIfAbsent(card, transfer) != null) {
            throw new IllegalArgumentException("A recipe transfer target is already registered for this card");
        }
    }

    /** Null leaves the viewer in control. A rejected module gesture must never fall through to native fill. */
    public static @Nullable AEBaseScreen<?> getTargetScreen(@Nullable Screen screen) {
        return screen instanceof AEBaseScreen<?> terminal && isTerminal(terminal)
                && TerminalModuleTransferKey.isDown() ? terminal : null;
    }

    private static boolean isTerminal(AEBaseScreen<?> screen) {
        return !(screen instanceof AESubScreen<?, ?>) && screen instanceof TerminalModuleScreen
                && screen.getMenu() instanceof MEStorageMenu;
    }

    /** Button discovery happens before the player holds a modifier. Do not scan ingredients or send here. */
    public static boolean hasTarget(@Nullable Screen screen, @Nullable RecipeHolder<?> recipe) {
        if (recipe == null || !(screen instanceof AEBaseScreen<?> terminal) || !isTerminal(terminal)) return false;
        var menu = (MEStorageMenu) terminal.getMenu();
        if (!isCurrent(menu)) return false;
        try {
            return candidates(menu, recipe).findAny().isPresent();
        } catch (RuntimeException exception) {
            MyoLogger.error("Terminal module recipe discovery failed for {}", recipe.id(), exception);
            return false;
        }
    }

    private static boolean isCurrent(MEStorageMenu menu) {
        var player = Minecraft.getInstance().player;
        return player != null && player.containerMenu == menu && player.isAlive() && !player.isSpectator();
    }

    /** Resolves afresh for every preview/click. A dry run never invokes a target's transfer method. */
    public static Result route(AEBaseScreen<?> screen, @Nullable RecipeHolder<?> recipe,
            boolean maxTransfer, boolean doTransfer) {
        if (screen instanceof AESubScreen<?, ?> || !(screen instanceof TerminalModuleScreen bridge)
                || !(screen.getMenu() instanceof MEStorageMenu menu)) {
            return failed("unavailable");
        }
        if (!isCurrent(menu)) return failed("unavailable");
        if (recipe == null) return failed("server_recipe_required");
        try {
            return route(menu, bridge.myotus$getModuleWidgets(), recipe, maxTransfer, doTransfer);
        } catch (RuntimeException exception) {
            MyoLogger.error("Terminal module recipe transfer failed for {}", recipe.id(), exception);
            return failed("unavailable");
        }
    }

    private static Stream<Item> candidates(MEStorageMenu menu, RecipeHolder<?> recipe) {
        return TerminalUpgradeHelper.getInstalledUpgradeItems(menu).stream()
                .filter(card -> card instanceof ITerminalModuleCard module && module.isAvailable())
                .filter(card -> TARGETS.containsKey(card) && TARGETS.get(card).supports(menu, recipe));
    }

    private static Result route(MEStorageMenu menu, TerminalModuleWidgets modules, RecipeHolder<?> recipe,
            boolean maxTransfer, boolean doTransfer) {
        var candidates = candidates(menu, recipe).toList();
        if (candidates.isEmpty()) return failed("no_target");
        Item selected = modules.getLastClickedModuleCard();
        Item card = candidates.contains(selected) ? selected : candidates.size() == 1 ? candidates.getFirst() : null;
        if (card == null) return failed("select_module");
        var target = TARGETS.get(card);
        Component error = target.getError(menu, recipe);
        if (error != null || !doTransfer) return new Result(card, error, false);
        boolean sent = target.transfer(menu, recipe, maxTransfer);
        return new Result(card, sent ? null : Component.translatable("myotus.recipe_transfer.unavailable"), sent);
    }

    private static Result failed(String key) {
        return new Result(null, Component.translatable("myotus.recipe_transfer." + key), false);
    }

    public record Result(@Nullable Item target, @Nullable Component error, boolean sent) {
        public boolean canTransfer() { return target != null && error == null; }

        public Component tooltip() {
            return error != null ? error : Component.translatable("myotus.recipe_transfer.target", target.getName(target.getDefaultInstance()));
        }
    }
}
