package me.myogoo.myotus.api;

import me.myogoo.myotus.api.network.IMyotusNetwork;
import me.myogoo.myotus.platform.AnnotationScanData;
import me.myogoo.myotus.platform.mod.ForgeModList;
import me.myogoo.myotus.util.reflect.SafeClass;
import me.myogoo.myotus.util.reflect.annotation.AnnotationScanner;
import net.minecraftforge.fml.loading.FMLEnvironment;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import appeng.api.config.Actionable;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.ICompositeWidget;
import appeng.menu.SlotSemantic;
import appeng.menu.me.common.MEStorageMenu;
import com.mojang.blaze3d.platform.InputConstants;
import me.myogoo.myotus.api.client.ITerminalModuleRecipeTransfer;
import me.myogoo.myotus.api.client.TerminalModuleContext;
import me.myogoo.myotus.api.client.ScrollableSlotModuleWidget;
import me.myogoo.myotus.api.client.TerminalModulePositionStore;
import me.myogoo.myotus.api.experience.ExperienceMath;
import me.myogoo.myotus.api.experience.ExperienceOperations;
import me.myogoo.myotus.api.experience.ExperienceStorageAdapter;
import me.myogoo.myotus.api.registrar.IConfigRegistrar;
import me.myogoo.myotus.api.registrar.ICreativeTabRegistrar;
import me.myogoo.myotus.api.terminal.ITerminalModuleProvider;
import me.myogoo.myotus.api.terminal.TerminalModuleContainer;
import me.myogoo.myotus.client.TerminalModuleRecipeTransfers;
import me.myogoo.myotus.client.TerminalModuleWidgets;
import me.myogoo.myotus.client.gui.widgets.KeyBindingButton;
import me.myogoo.myotus.config.MyotusClientConfig;
import me.myogoo.myotus.dto.MyoModDto;
import me.myogoo.myotus.menu.TerminalCardAccess;
import me.myogoo.myotus.menu.TerminalModuleSlots;
import me.myogoo.myotus.menu.TerminalUpgradeHelper;
import me.myogoo.myotus.util.mod.ModIntegrationManager;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeConfigSpec;
import org.objectweb.asm.Type;

import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Static entry point for the Myotus public API.
 *
 * <p>Use this class when you need quick access to the shared API services without
 * storing the {@link IMyotusAPI} instance yourself.</p>
 *
 * <p>Optional integration markers are discovered from annotations such as
 * {@code @MyoMod}; this API exposes the runtime services used by integration
 * code after it is active.</p>
 */
public final class MyotusAPI {
    private static final IntegrationsApi INTEGRATIONS = IntegrationsApi.INSTANCE;
    private static final TerminalUpgradesApi TERMINAL_UPGRADES = TerminalUpgradesApi.INSTANCE;
    private static final TerminalCardsApi TERMINAL_CARDS = new TerminalCardsApi();
    private static final TerminalModulesApi TERMINAL_MODULES = new TerminalModulesApi();
    private static final ExperienceApi EXPERIENCE = ExperienceApi.INSTANCE;

    private static IMyotusAPI instance;
    private static final InitializationTask INTEGRATIONS_INITIALIZER = new InitializationTask(() -> {
        SafeClass.setDedicatedServer(FMLEnvironment.dist.isDedicatedServer());
        AnnotationScanner.setAnnotationProvider(AnnotationScanData::getAnnotations);
        ModIntegrationManager.setModList(ForgeModList.INSTANCE);
    });

    private MyotusAPI() {
    }

    /**
     * Returns the shared Myotus API implementation.
     *
     * <p>This method throws if the API has not been initialized yet. External
     * integrations should normally call it during or after mod setup, not from
     * static initializers.</p>
     *
     * @return the shared API instance
     */
    public static IMyotusAPI get() {
        return Objects.requireNonNull(instance, "MyotusAPI has not been initialized yet!");
    }

    /** Returns the shared API when initialization has completed. */
    public static Optional<IMyotusAPI> tryGet() {
        return Optional.ofNullable(instance);
    }

    /**
     * Returns whether the API instance is ready to use.
     *
     * @return {@code true} if {@link #get()} can be called safely
     */
    public static boolean isInitialized() {
        return instance != null;
    }

    /**
     * Returns the registrar for terminal configuration tabs.
     *
     * @return the config tab registrar
     */
    public static IConfigRegistrar configTabs() {
        return get().configTabs();
    }

    /**
     * Returns the registrar for entries in the shared Myotus creative tab.
     *
     * @return the creative tab registrar
     */
    public static ICreativeTabRegistrar creativeTabs() {
        return get().creativeTabs();
    }

    /**
     * Returns the API for Myotus-managed optional integrations.
     *
     * @return the integration API
     */
    public static IntegrationsApi integrations() {
        INTEGRATIONS_INITIALIZER.run();
        return INTEGRATIONS;
    }

    /**
     * Returns the API for terminal upgrade slot helpers.
     *
     * @return the terminal upgrade API
     * @deprecated Use {@link #terminalCards()}; this facade retains the legacy contract.
     */
    @Deprecated(forRemoval = true)
    public static TerminalUpgradesApi terminalUpgrades() {
        return TERMINAL_UPGRADES;
    }

    /** Shared slot queries for both upgrade cards and module cards. */
    public static TerminalCardsApi terminalCards() {
        return TERMINAL_CARDS;
    }

    /** Common-side registration of permanent, synchronized module slots. */
    public static TerminalModulesApi terminalModules() {
        return TERMINAL_MODULES;
    }

    /**
     * Returns helpers for Applied Experienced / {@code fluid:xp} calculations.
     *
     * @return the experience calculation API
     */
    public static ExperienceApi experience() {
        return EXPERIENCE;
    }

    /**
     * Public API for Myotus-managed optional integrations.
     */
    public static final class IntegrationsApi {
        private static final IntegrationsApi INSTANCE = new IntegrationsApi();

        private IntegrationsApi() {
        }

        /** Returns the active integration matching {@code id}, if one is available. */
        public Optional<MyoModDto> find(String id) {
            return Optional.ofNullable(ModIntegrationManager.get(id));
        }

        /** Returns the unambiguous annotation registered for {@code id}, if one exists. */
        public Optional<Class<? extends Annotation>> findAnnotation(String id) {
            return Optional.ofNullable(ModIntegrationManager.getClass(id));
        }

        /** Returns the annotation class that activated {@code integration}, if it is still active. */
        public Optional<Class<? extends Annotation>> findAnnotation(MyoModDto integration) {
            return Optional.ofNullable(ModIntegrationManager.getClass(integration));
        }

        public boolean isLoaded(String id) {
            return ModIntegrationManager.isLoaded(id);
        }

        public boolean isLoaded(Class<? extends Annotation> annotationClass) {
            return ModIntegrationManager.isLoaded(annotationClass);
        }

        public boolean isLoaded(Type annotationType) {
            return ModIntegrationManager.isLoaded(annotationType);
        }

        public boolean isLoaded(MyoModDto mod) {
            return ModIntegrationManager.isLoaded(mod);
        }

        public boolean isRegistered(String id) {
            return ModIntegrationManager.isRegistered(id);
        }

        public boolean isRegistered(Class<? extends Annotation> annotationClass) {
            return ModIntegrationManager.isRegistered(annotationClass);
        }

        public Map<MyoModDto, Class<? extends Annotation>> activeIntegrations() {
            return ModIntegrationManager.getActiveIntegrations();
        }
    }

    /**
     * Compatibility API for terminal card slots, including both upgrades and modules.
     *
     * <p>Existing method names and behavior are retained. New code should use {@link #terminalCards()}.</p>
     *
     * @deprecated Use {@link TerminalCardsApi} and its card-named query methods.
     */
    @Deprecated(forRemoval = true)
    public static final class TerminalUpgradesApi {
        private static final TerminalUpgradesApi INSTANCE = new TerminalUpgradesApi();

        private TerminalUpgradesApi() {
        }

        public List<ItemStack> installedUpgrades(MEStorageMenu menu) {
            return TerminalUpgradeHelper.getInstalledUpgrades(menu);
        }

        public Set<Item> installedUpgradeItems(MEStorageMenu menu) {
            return TerminalUpgradeHelper.getInstalledUpgradeItems(menu);
        }

        public List<ItemStack> availableUpgradeCards(MEStorageMenu menu) {
            return TerminalUpgradeHelper.getAvailableUpgradeCards(menu);
        }

        public List<Component> availableUpgradeTooltip(MEStorageMenu menu) {
            return TerminalUpgradeHelper.getAvailableUpgradeTooltip(menu);
        }

        public boolean hasUpgrade(MEStorageMenu menu, Item upgradeItem) {
            return TerminalUpgradeHelper.hasUpgrade(menu, upgradeItem);
        }

        public boolean hasUpgrade(MEStorageMenu menu, ResourceLocation itemId) {
            return TerminalUpgradeHelper.hasUpgrade(menu, itemId);
        }

        public int countUpgrade(MEStorageMenu menu, Item upgradeItem) {
            return TerminalUpgradeHelper.countUpgrade(menu, upgradeItem);
        }

        public int countUpgrade(MEStorageMenu menu, ResourceLocation itemId) {
            return TerminalUpgradeHelper.countUpgrade(menu, itemId);
        }

        public boolean canInsertUpgrade(Iterable<ItemStack> installedStacks, int slot, ItemStack stack) {
            return TerminalUpgradeHelper.canInsertUpgrade(installedStacks, slot, stack);
        }
    }

    /** Queries return defensive stack snapshots; never mutate a menu through these results. */
    public static final class TerminalCardsApi {
        private TerminalCardsApi() {}

        /** Detached snapshot of the active, available card, independent of panel visibility. */
        public Optional<ItemStack> installedCard(MEStorageMenu menu, Item card) {
            return TerminalCardAccess.installedCard(menu, card);
        }

        /** Checks the live server menu, player and slot locks. Never grants permission for a later edit. */
        public boolean canEditInstalledCard(MEStorageMenu menu, Item card) {
            return TerminalCardAccess.canEditInstalledCard(menu, card);
        }

        /**
         * Edits a detached copy on the server, then rechecks ownership, locks and the original stack.
         * Returns false for a stale or unauthorized edit or changes to item/count. An accepted no-op
         * returns true without writing. Exceptions from the editor propagate before any commit.
         */
        public boolean updateInstalledCard(MEStorageMenu menu, Item card, Consumer<ItemStack> edit) {
            return TerminalCardAccess.updateInstalledCard(menu, card, edit);
        }

        public List<ItemStack> installedCards(MEStorageMenu menu) {
            return TerminalUpgradeHelper.getInstalledUpgrades(Objects.requireNonNull(menu, "menu"));
        }

        public Set<Item> installedCardItems(MEStorageMenu menu) {
            return TerminalUpgradeHelper.getInstalledUpgradeItems(Objects.requireNonNull(menu, "menu"));
        }

        public List<ItemStack> availableCards(MEStorageMenu menu) {
            return TerminalUpgradeHelper.getAvailableUpgradeCards(Objects.requireNonNull(menu, "menu"));
        }

        public List<Component> availableCardTooltip(MEStorageMenu menu) {
            return TerminalUpgradeHelper.getAvailableUpgradeTooltip(Objects.requireNonNull(menu, "menu"));
        }

        public boolean hasCard(MEStorageMenu menu, Item card) {
            return TerminalUpgradeHelper.hasUpgrade(Objects.requireNonNull(menu, "menu"),
                    Objects.requireNonNull(card, "card"));
        }

        public boolean hasCard(MEStorageMenu menu, ResourceLocation itemId) {
            return TerminalUpgradeHelper.hasUpgrade(Objects.requireNonNull(menu, "menu"),
                    Objects.requireNonNull(itemId, "itemId"));
        }

        public int countCard(MEStorageMenu menu, Item card) {
            return TerminalUpgradeHelper.countUpgrade(Objects.requireNonNull(menu, "menu"),
                    Objects.requireNonNull(card, "card"));
        }

        public int countCard(MEStorageMenu menu, ResourceLocation itemId) {
            return TerminalUpgradeHelper.countUpgrade(Objects.requireNonNull(menu, "menu"),
                    Objects.requireNonNull(itemId, "itemId"));
        }

        public boolean canInsertCard(Iterable<ItemStack> installedStacks, int slot, ItemStack stack) {
            return TerminalUpgradeHelper.canInsertUpgrade(Objects.requireNonNull(installedStacks, "installedStacks"),
                    slot, Objects.requireNonNull(stack, "stack"));
        }
    }

    /** Slot providers must be registered in common setup on both client and server. */
    public static final class TerminalModulesApi {
        private TerminalModulesApi() {}

        /** Register a panel-only module in common setup. It contributes no packet slots. */
        public void register(Item moduleCard) {
            TerminalModuleSlots.register(moduleCard);
        }

        /**
         * Returns the persistent card container shared by viewers of the same host.
         * @param size stable logical capacity (1–256), independent of the number of visible rows
         * @throws IllegalArgumentException if the capacity is out of range or differs for the same live card
         */
        public TerminalModuleContainer getOrCreateContainer(MEStorageMenu menu, Item moduleCard, int size) {
            return TerminalModuleSlots.getOrCreateContainer(menu, moduleCard, size);
        }

        /**
         * Register once, after item registration and before any terminal opens (e.g. common setup's enqueueWork).
         * Requires an {@link ITerminalModuleCard}. The provider runs for every terminal, even when the card is
         * absent, so installing/removing cards never changes packet slot indices. Registration order is normalized
         * by item registry ID; each provider must return the same slot order/count on both sides.
         * Myotus wraps native slots to enforce live card presence and protect the open terminal's backing item.
         *
         * @throws IllegalArgumentException for invalid or duplicate registrations
         * @throws IllegalStateException if terminal slot initialization has already begun
         */
        public void register(Item moduleCard, SlotSemantic semantic, ITerminalModuleProvider provider) {
            TerminalModuleSlots.register(moduleCard, semantic, provider);
        }

        /** Immutable list of managed slots, or an empty list before initialization/for an unknown module. */
        public List<Slot> slots(MEStorageMenu menu, Item moduleCard) {
            return TerminalModuleSlots.slots(Objects.requireNonNull(menu, "menu"),
                    Objects.requireNonNull(moduleCard, "moduleCard"));
        }

        /** One state per menu and card. An incompatible second request fails before running its factory. */
        public <T> T getOrCreateState(MEStorageMenu menu, Item moduleCard, Class<T> type,
                Function<MEStorageMenu, ? extends T> factory) {
            return TerminalModuleSlots.getOrCreateState(menu, moduleCard, type, factory);
        }

        /** Returns the stored state if it matches the requested type, or empty if absent or incompatible. */
        public <T> Optional<T> getState(MEStorageMenu menu, Item moduleCard, Class<T> type) {
            return TerminalModuleSlots.getState(menu, moduleCard, type);
        }

        public boolean isInstalled(MEStorageMenu menu, Item moduleCard) {
            Objects.requireNonNull(moduleCard, "moduleCard");
            return moduleCard instanceof ITerminalModuleCard && terminalCards().hasCard(menu, moduleCard);
        }
    }

    /**
     * Public API for raw vanilla experience calculations and stable experience integration ids.
     */
    public static final class ExperienceApi {
        private static final ExperienceApi INSTANCE = new ExperienceApi();
        private final ExperienceOperations operations = new ExperienceOperations();

        private ExperienceApi() {
        }

        public String appliedModId() {
            return ExperienceMath.APPLIED_EXPERIENCED_MOD_ID;
        }

        public String appliedAeKeyId() {
            return ExperienceMath.APPLIED_EXPERIENCED_AE_KEY_ID;
        }

        public String appliedAmountComponentId() {
            return ExperienceMath.APPLIED_EXPERIENCED_AMOUNT_COMPONENT_ID;
        }

        public String fluidXpId() {
            return ExperienceMath.FLUID_XP_ID;
        }

        /** Returns the built-in raw-XP adapter for Applied Experienced's custom AE key. */
        public ExperienceStorageAdapter appliedExperiencedStorage() {
            return operations.appliedExperiencedStorage();
        }

        /**
         * Creates an explicit fluid adapter. The conversion must come from the owning fluid integration's
         * configuration; experience fluid tags do not define a universal conversion rate.
         */
        public ExperienceStorageAdapter fluidStorage(Predicate<AEKey> matcher, long storageUnitsPerExperience) {
            return operations.fluidStorage(matcher, storageUnitsPerExperience);
        }

        /** Creates a fluid adapter for Myotus' recognized XP-fluid tags using an explicit conversion. */
        public ExperienceStorageAdapter taggedFluidStorage(long storageUnitsPerExperience) {
            return operations.taggedFluidStorage(storageUnitsPerExperience);
        }

        /**
         * Snapshots the server's default fluid conversion and registry-ID exceptions.
         * Exceptions also recognize untagged fluids. Fractions pool only between fluids with the same rate.
         * Obtain a fresh adapter after server configuration changes; explicit-rate adapters are unaffected.
         */
        public ExperienceStorageAdapter configuredFluidStorage() {
            return operations.configuredFluidStorage();
        }

        public List<ExperienceMath.ExperienceSource> anvilSourcePriority(long fluidXp) {
            return ExperienceMath.anvilSourcePriority(fluidXp);
        }

        public List<ExperienceMath.ExperienceSource> anvilSourcePriority(boolean includeFluidXp) {
            return ExperienceMath.anvilSourcePriority(includeFluidXp);
        }

        public List<ExperienceMath.ExperienceSource> defaultAnvilSourcePriority() {
            return ExperienceMath.DEFAULT_ANVIL_SOURCE_PRIORITY;
        }

        public long total(long appliedExperience, long fluidXp) {
            return ExperienceMath.totalExperience(appliedExperience, fluidXp);
        }

        public long total(long playerExperience, long fluidXp, long appliedExperienceAmount) {
            return ExperienceMath.totalExperience(playerExperience, fluidXp, appliedExperienceAmount);
        }

        /** Creates a pure, non-mutating payment plan from named raw-XP balances. */
        public ExperienceMath.MyoExperience plan(long requiredExperience,
                ExperienceMath.ExperienceAmounts availableAmounts,
                List<ExperienceMath.ExperienceSource> sourcePriority) {
            return ExperienceMath.planConsumption(requiredExperience, availableAmounts, sourcePriority);
        }

        /** Creates a pure, non-mutating payment plan using the default source priority. */
        public ExperienceMath.MyoExperience plan(long requiredExperience,
                ExperienceMath.ExperienceAmounts availableAmounts) {
            return plan(requiredExperience, availableAmounts, ExperienceMath.DEFAULT_ANVIL_SOURCE_PRIORITY);
        }

        public long totalForLevel(int level) {
            return ExperienceMath.totalExperienceForLevel(level);
        }

        public int levelForTotal(long total) {
            return ExperienceMath.levelForTotalExperience(total);
        }

        public long intoLevel(long total) {
            return ExperienceMath.experienceIntoLevel(total);
        }

        public long toNextLevel(int level) {
            return ExperienceMath.experienceToNextLevel(level);
        }

        public long vanillaAnvilCost(int currentLevel, int levelCost) {
            return ExperienceMath.vanillaAnvilExperienceCost(currentLevel, levelCost);
        }

        public long vanillaAnvilCost(int currentLevel, int levelCost, float experienceProgress) {
            return ExperienceMath.vanillaAnvilExperienceCost(currentLevel, levelCost, experienceProgress);
        }

        public long vanillaAnvilCost(Player player, int levelCost) {
            Objects.requireNonNull(player, "player");
            return vanillaAnvilCost(player.experienceLevel, levelCost, player.experienceProgress);
        }

        public long apothicAnvilCost(int levelCost) {
            return ExperienceMath.apothicAnvilExperienceCost(levelCost);
        }

        public long apothicEnchantingTableCost(int level, int slot) {
            return ExperienceMath.apothicEnchantingTableExperienceCost(level, slot);
        }

        public long apothicLibraryPointsForLevel(int level) {
            return ExperienceMath.apothicLibraryPointsForLevel(level);
        }

        public boolean hasNetworkSource(MEStorage storage, ExperienceMath.ExperienceSource source) {
            return operations.hasNetworkSource(storage, source);
        }

        /** Returns whether a positive, complete XP unit is stored for an explicit adapter. */
        public boolean hasNetworkSource(MEStorage storage, ExperienceStorageAdapter adapter) {
            return operations.hasNetworkSource(storage, adapter);
        }

        /**
         * Returns selectable/usable anvil XP source priority for the selected source.
         *
         * <p>Network-backed sources are included only when the current ME storage, energy source, and
         * action source can actually extract a positive amount. The player source is always available and
         * is placed first only when explicitly selected.</p>
         */
        public List<ExperienceMath.ExperienceSource> availableAnvilSourcePriority(IEnergySource energySource,
                MEStorage storage, IActionSource actionSource, ExperienceMath.ExperienceSource selectedSource) {
            return operations.availableAnvilSourcePriority(energySource, storage, actionSource, selectedSource);
        }

        /**
         * Returns the usable priority with explicitly configured network adapters. A fluid source is only
         * considered when its conversion adapter is included.
         */
        public List<ExperienceMath.ExperienceSource> availableAnvilSourcePriority(IEnergySource energySource,
                MEStorage storage, IActionSource actionSource, ExperienceMath.ExperienceSource selectedSource,
                List<ExperienceStorageAdapter> storageAdapters) {
            return operations.availableAnvilSourcePriority(energySource, storage, actionSource, selectedSource,
                    storageAdapters);
        }

        public long playerRaw(Player player) {
            return operations.playerRaw(player);
        }

        public ExperienceMath.MyoExperience planPayment(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, Player player, long requiredExperience,
                List<ExperienceMath.ExperienceSource> sourcePriority) {
            return operations.planPayment(energySource, storage, actionSource, player, requiredExperience,
                    sourcePriority);
        }

        public ExperienceMath.MyoExperience planPayment(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, long playerExperience, long requiredExperience,
                List<ExperienceMath.ExperienceSource> sourcePriority) {
            return operations.planPayment(energySource, storage, actionSource, playerExperience,
                    requiredExperience, sourcePriority);
        }

        public ExperienceMath.MyoExperience planPayment(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, Player player, long requiredExperience,
                List<ExperienceMath.ExperienceSource> sourcePriority,
                List<ExperienceStorageAdapter> storageAdapters) {
            return operations.planPayment(energySource, storage, actionSource, player, requiredExperience,
                    sourcePriority, storageAdapters);
        }

        public ExperienceMath.MyoExperience planPayment(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, long playerExperience, long requiredExperience,
                List<ExperienceMath.ExperienceSource> sourcePriority,
                List<ExperienceStorageAdapter> storageAdapters) {
            return operations.planPayment(energySource, storage, actionSource, playerExperience,
                    requiredExperience, sourcePriority, storageAdapters);
        }

        public boolean canConsume(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
                Player player, long requiredExperience, List<ExperienceMath.ExperienceSource> sourcePriority) {
            return operations.canConsume(energySource, storage, actionSource, player, requiredExperience,
                    sourcePriority);
        }

        public boolean canConsume(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
                Player player, long requiredExperience, List<ExperienceMath.ExperienceSource> sourcePriority,
                List<ExperienceStorageAdapter> storageAdapters) {
            return operations.canConsume(energySource, storage, actionSource, player, requiredExperience,
                    sourcePriority, storageAdapters);
        }

        /**
         * Consumes required raw XP from ME storage and the player according to {@code sourcePriority}.
         *
         * <p>The method plans from current extractable network amounts, simulates every planned network
         * extraction, modulates network extraction first, and deducts player XP last. A failed preflight
         * does not mutate state. AE2 does not provide a transaction spanning multiple storage adapters, so
         * callers that supply more than one network adapter must serialize competing mutations themselves.</p>
         */
        public boolean consume(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
                Player player, long requiredExperience, List<ExperienceMath.ExperienceSource> sourcePriority) {
            return operations.consume(energySource, storage, actionSource, player, requiredExperience,
                    sourcePriority);
        }

        public boolean consume(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
                Player player, long requiredExperience, List<ExperienceMath.ExperienceSource> sourcePriority,
                List<ExperienceStorageAdapter> storageAdapters) {
            return operations.consume(energySource, storage, actionSource, player, requiredExperience,
                    sourcePriority, storageAdapters);
        }

        /**
         * Returns the raw XP amount visibly stored in ME storage for the given source.
         *
         * <p>This is a storage snapshot only. It does not prove that the amount can be extracted with
         * the supplied grid energy or action source. Use {@link #canExtract} or
         * {@link #extractExact} for payment decisions.</p>
         */
        public long stored(MEStorage storage, ExperienceMath.ExperienceSource source) {
            return operations.stored(storage, source);
        }

        public long stored(MEStorage storage, ExperienceStorageAdapter adapter) {
            return operations.stored(storage, adapter);
        }

        /**
         * Returns the amount that the current energy source and storage report as extractable in a
         * simulation pass. This is useful for UI estimates; payment code should still use
         * {@link #extractExact} and check its boolean result.
         */
        public long extractable(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, ExperienceMath.ExperienceSource source) {
            return operations.extractable(energySource, storage, actionSource, source);
        }

        public long extractable(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, ExperienceStorageAdapter adapter) {
            return operations.extractable(energySource, storage, actionSource, adapter);
        }

        public boolean canExtract(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, long amount, ExperienceMath.ExperienceSource source) {
            return operations.canExtract(energySource, storage, actionSource, amount, source);
        }

        public boolean canExtract(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, long amount, ExperienceStorageAdapter adapter) {
            return operations.canExtract(energySource, storage, actionSource, amount, adapter);
        }

        /**
         * Extracts exactly {@code amount} raw XP from matching ME storage entries when possible.
         *
         * <p>The method simulates first and only modulates when the simulation can satisfy the full
         * request. It returns {@code false} if the simulation or the real extraction does not remove the
         * full amount. Like AE2 storage operations generally, it cannot roll back a concurrent partial
         * extraction that happens after a successful simulation, so callers must treat {@code false} as
         * payment failure.</p>
         */
        public boolean extractExact(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, long amount, ExperienceMath.ExperienceSource source) {
            return operations.extractExact(energySource, storage, actionSource, amount, source);
        }

        public boolean extractExact(IEnergySource energySource, MEStorage storage,
                IActionSource actionSource, long amount, ExperienceStorageAdapter adapter) {
            return operations.extractExact(energySource, storage, actionSource, amount, adapter);
        }

        /**
         * Best-effort extraction helper. The return value is the raw XP amount actually extracted; callers
         * that need payment semantics must compare it with the requested amount or prefer
         * {@link #extractExact}.
         */
        public long extract(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
                long amount, ExperienceMath.ExperienceSource source, Actionable actionable) {
            return operations.extract(energySource, storage, actionSource, amount, source, actionable);
        }

        public long extract(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
                long amount, ExperienceStorageAdapter adapter, Actionable actionable) {
            return operations.extract(energySource, storage, actionSource, amount, adapter, actionable);
        }

        public boolean matchesSource(AEKey key, ExperienceMath.ExperienceSource source) {
            return operations.matchesSource(key, source);
        }

        public boolean matchesSource(AEKey key, ExperienceStorageAdapter adapter) {
            return operations.matchesSource(key, adapter);
        }

        /** Checks XP-fluid tags only; use matchesSource(key, FLUID_XP) to include configured IDs. */
        public boolean isXpFluid(AEKey key) {
            return operations.isXpFluid(key);
        }
    }

    /**
     * Returns the shared networking API used to register and send Myotus packets.
     *
     * @return the networking API
     */
    public static IMyotusNetwork network() {
        return get().network();
    }

    /** Client-only public API. */
    public static final class Client {
        private Client() {
        }

        /**
         * Adds a GUI widget after the matching common-side module registration. Register once
         * in client setup's {@code enqueueWork}. Slotless panels use the same factory contract.
         *
         * <p>The factory is called while the card is installed in any {@link AEBaseScreen} whose menu
         * extends {@link MEStorageMenu}, excluding temporary {@code AESubScreen} settings screens.
         * Its context supplies the typed menu, common semantic and initial stack snapshot. Return
         * a new widget with dialog-relative bounds. The same widget survives resizing and card component
         * changes; use the screen's menu to read current card data. Removal discards the widget and its
         * screen children. Reinstallation creates a new widget. The widget may adjust its layout in
         * {@link ICompositeWidget#populateScreen}.</p>
         *
         * <p>For a movable slotless module, extend
         * {@link me.myogoo.myotus.api.client.AbstractTerminalModuleWidget}. It shares placement, dragging,
         * snapping, position persistence and layering with the standard native-slot panel. Use its content
         * hooks, not screen-global vanilla children, for movement-aware rendering and mouse input.</p>
         *
         * <p>This is presentation only: shared lifecycle behavior uses {@link ITerminalCard}, while native slots
         * are registered through {@link #terminalModules()}. Existing upgrade-card widgets remain supported;
         * new GUI/slot modules should implement {@link ITerminalModuleCard}.
         * Any action packet must revalidate the installed card and action permissions on the server.</p>
         *
         * @throws IllegalArgumentException if the item is not a module card or already has a widget
         * @throws IllegalStateException if the common definition is missing
         * @throws NullPointerException if the card or factory is null
         */
        public static void registerTerminalModule(Item card,
                Function<TerminalModuleContext, ? extends ICompositeWidget> factory) {
            Objects.requireNonNull(factory, "factory");
            var semantic = TerminalModuleSlots.registeredSemantic(card);
            TerminalModuleWidgets.register(card, (screen, stack) -> {
                if (!(screen.getMenu() instanceof MEStorageMenu menu)) {
                    throw new IllegalStateException("Expected an MEStorageMenu for terminal module " + card);
                }
                return factory.apply(new TerminalModuleContext(screen, menu, stack, semantic));
            });
        }

        /** Presentation for upgrade cards, which do not declare native module slots. */
        public static void registerTerminalModule(Item card,
                BiFunction<AEBaseScreen<?>, ItemStack, ? extends ICompositeWidget> factory) {
            if (card instanceof ITerminalModuleCard) {
                throw new IllegalArgumentException("Module cards require a TerminalModuleContext factory");
            }
            TerminalModuleWidgets.register(card, factory);
        }

        /**
         * Registers a viewer-neutral recipe transfer target for a module card on the client setup work queue,
         * after item registration. Register once; the adapter must not retain a screen or menu.
         * The last clicked compatible module is preferred, or the sole compatible module is used automatically.
         * Multiple compatible modules without a matching selection require clicking the desired module first.
         * This only routes explicit module transfers; server validation remains the addon's responsibility.
         */
        public static void registerTerminalModuleRecipeTransfer(Item card, ITerminalModuleRecipeTransfer transfer) {
            TerminalModuleRecipeTransfers.register(card, transfer);
        }

        /**
         * Includes an addon-owned position in Myotus's reset-positions action, even without an active panel.
         * Register on the client setup work queue, independently of widget creation. Repeated registration
         * of the same value is ignored; registration does not read or save the value.
         *
         * <p>Use a client config value accepting an empty list (automatic placement) or two integers
         * (dialog-relative x/y), without a restart requirement. Its config must be loaded when resetting.
         * Reset sets every registered value to an empty list and saves it through its owning config.
         * Custom widgets must reread the value during layout to observe resets.</p>
         *
         * @throws NullPointerException if savedPosition is null
         */
        public static void registerTerminalModulePosition(ForgeConfigSpec.ConfigValue<List<Integer>> savedPosition) {
            MyotusClientConfig.CLIENT.registerTerminalModulePosition(savedPosition);
        }

        /** Standard five-row native-slot panel with per-card position storage. */
        public static ScrollableSlotModuleWidget scrollableSlotPanel(MEStorageMenu menu, SlotSemantic semantic) {
            return new ScrollableSlotModuleWidget(menu, semantic);
        }

        /** Standard five-row native-slot panel with addon-owned position storage. */
        public static ScrollableSlotModuleWidget scrollableSlotPanel(MEStorageMenu menu, SlotSemantic semantic,
                TerminalModulePositionStore positionStore) {
            return new ScrollableSlotModuleWidget(menu, semantic, Objects.requireNonNull(positionStore, "positionStore"));
        }

        public static final class Widgets {
            private Widgets() {
            }

            public static AbstractButton keyBindingButton(Component label,
                    Consumer<List<InputConstants.Key>> changeListener) {
                return new KeyBindingButton(label, changeListener);
            }

            public static AbstractButton keyBindingButton(Component label, InputConstants.Key initialKey,
                    Consumer<List<InputConstants.Key>> changeListener) {
                return new KeyBindingButton(label, initialKey, changeListener);
            }
        }
    }

    /**
     * Internal bootstrap hook used by Myotus to install the API implementation.
     *
     * @param api the API implementation
     */
    public static void _setInstance(IMyotusAPI api) {
        if (instance != null) {
            throw new IllegalStateException("MyotusAPI instance is already set!");
        }
        instance = Objects.requireNonNull(api, "api");
    }

    static final class InitializationTask {
        private volatile Thread initializingThread;
        private final FutureTask<Void> task;

        InitializationTask(Runnable initializer) {
            this.task = new FutureTask<>(() -> {
                this.initializingThread = Thread.currentThread();
                try {
                    initializer.run();
                    return null;
                } finally {
                    this.initializingThread = null;
                }
            });
        }

        void run() {
            if (Thread.currentThread() == this.initializingThread) {
                return;
            }
            this.task.run();
            try {
                this.task.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while initializing Myotus integrations", e);
            } catch (ExecutionException e) {
                throw propagate(e.getCause());
            }
        }

        private static RuntimeException propagate(Throwable cause) {
            if (cause instanceof RuntimeException runtimeException) {
                return runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            return new IllegalStateException("Failed to initialize Myotus integrations", cause);
        }
    }
}
