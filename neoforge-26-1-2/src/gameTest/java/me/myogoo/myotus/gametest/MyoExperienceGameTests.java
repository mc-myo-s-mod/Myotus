package me.myogoo.myotus.gametest;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.implementations.menuobjects.ItemMenuHost;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.ILinkStatus;
import appeng.api.storage.ITerminalHost;
import appeng.api.storage.MEStorage;
import appeng.api.util.IConfigManager;
import appeng.core.definitions.AEItems;
import appeng.menu.ISubMenu;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.api.MyotusAPI;
import me.myogoo.myotus.api.experience.ExperienceMath;
import me.myogoo.myotus.api.experience.ExperienceStorageAdapter;
import me.myogoo.myotus.config.MyotusConfig;
import me.myogoo.myotus.init.MyoItems;
import me.myogoo.myotus.menu.MyoSlotSemantics;
import me.myogoo.myotus.menu.PlayerUpgradeContainer;
import me.myogoo.myotus.menu.TerminalUpgradeStorageKey;
import me.myogoo.myotus.menu.WirelessTerminalUpgradeTransfer;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.fml.ModList;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static me.myogoo.myotus.api.experience.ExperienceMath.ExperienceSource.APPLIED_EXPERIENCED_AMOUNT;
import static me.myogoo.myotus.api.experience.ExperienceMath.ExperienceSource.FLUID_XP;
import static me.myogoo.myotus.api.experience.ExperienceMath.ExperienceSource.PLAYER;

public final class MyoExperienceGameTests {
    public static final Identifier TEST_INSTANCE_TYPE_ID = Myotus.makeId("experience");
    public static final MapCodec<? extends GameTestInstance> CODEC = MyoExperienceGameTestInstance.CODEC;
    private static final Identifier STRUCTURE = Myotus.makeId("empty");
    private static final Holder<TestEnvironmentDefinition<?>> ENVIRONMENT =
            Holder.direct(new TestEnvironmentDefinition.AllOf());
    private static final List<TestRegistration> TESTS = List.of(
            test("ssec_registers_myotus_commands_and_retains_admin_permission", 20,
                    CommandGameTests::ssecRegistersMyotusCommandsAndRetainsAdminPermission),
            test("mixed_fluid_rates_preserve_exact_debits_and_remainders", 20,
                    MyoExperienceGameTests::mixedFluidRatesPreserveExactDebitsAndRemainders),
            test("fluid_remainders_pool_only_within_equal_rates", 20,
                    MyoExperienceGameTests::fluidRemaindersPoolOnlyWithinEqualRates),
            test("mixed_rate_simulation_releases_incomplete_energy_reservations", 20,
                    MyoExperienceGameTests::mixedRateSimulationReleasesIncompleteEnergyReservations),
            test("configured_fluid_rates_recognize_tags_and_explicit_ids", 20,
                    MyoExperienceGameTests::configuredFluidRatesRecognizeTagsAndExplicitIds),
            test("sparse_upgrade_slots_reject_duplicate_cards", 20,
                    MyoExperienceGameTests::sparseUpgradeSlotsRejectDuplicateCards),
            test("exposes_stable_experience_integration_ids", 20,
                    MyoExperienceGameTests::exposesStableExperienceIntegrationIds),
            test("vanilla_level_conversions_round_trip_boundary_values", 20,
                    MyoExperienceGameTests::vanillaLevelConversionsRoundTripBoundaryValues),
            test("anvil_priority_includes_fluid_xp_only_when_available", 20,
                    MyoExperienceGameTests::anvilPriorityIncludesFluidXpOnlyWhenAvailable),
            test("myo_experience_uses_default_anvil_priority", 20,
                    MyoExperienceGameTests::myoExperienceUsesDefaultAnvilPriority),
            test("myo_experience_supports_custom_priority_and_missing_experience", 20,
                    MyoExperienceGameTests::myoExperienceSupportsCustomPriorityAndMissingExperience),
            test("vanilla_and_apothic_costs_stay_semantically_separate", 20,
                    MyoExperienceGameTests::vanillaAndApothicCostsStaySemanticallySeparate),
            test("apothic_enchanting_and_library_calculations_stay_separate", 20,
                    MyoExperienceGameTests::apothicEnchantingAndLibraryCalculationsStaySeparate),
            test("ae2_fluid_adapter_uses_explicit_storage_unit_conversion", 20,
                    MyoExperienceGameTests::ae2FluidAdapterUsesExplicitStorageUnitConversion),
            test("ae2_simulated_fluid_extraction_is_side_effect_free", 20,
                    MyoExperienceGameTests::ae2SimulatedFluidExtractionIsSideEffectFree),
            test("ae2_exact_extraction_with_insufficient_energy_is_atomic_before_modulation", 20,
                    MyoExperienceGameTests::ae2ExactExtractionWithInsufficientEnergyIsAtomicBeforeModulation),
            test("ae2_energy_simulation_is_cumulative_across_matching_keys", 20,
                    MyoExperienceGameTests::ae2EnergySimulationIsCumulativeAcrossMatchingKeys),
            test("ae2_planning_releases_energy_for_incomplete_experience_units", 20,
                    MyoExperienceGameTests::ae2PlanningReleasesEnergyForIncompleteExperienceUnits),
            test("ae2_consume_debits_network_and_server_player_exactly", 20,
                    MyoExperienceGameTests::ae2ConsumeDebitsNetworkAndServerPlayerExactly),
            test("ae2_storage_keys_cannot_belong_to_multiple_experience_sources", 20,
                    MyoExperienceGameTests::ae2StorageKeysCannotBelongToMultipleExperienceSources),
            test("ae2_storage_menu_applies_terminal_upgrade_mixin_contract", 40,
                    MyoExperienceGameTests::ae2StorageMenuAppliesTerminalUpgradeMixinContract),
            test("terminal_upgrades_survive_player_cloning", 20,
                    MyoExperienceGameTests::terminalUpgradesSurvivePlayerCloning),
            test("wireless_terminal_recipes_preserve_upgrade_sources", 20,
                    MyoExperienceGameTests::wirelessTerminalRecipesPreserveUpgradeSources),
            test("wireless_upgrade_migration_reopen_and_clone", 20,
                    MyoExperienceGameTests::wirelessUpgradeMigrationReopenAndClone),
            test("wireless_upgrade_full_inventory_preserves_raw_remainders", 20,
                    MyoExperienceGameTests::wirelessUpgradeFullInventoryPreservesRawRemainders),
            test("wireless_upgrade_legacy_identity_and_destination_protection", 20,
                    MyoExperienceGameTests::wirelessUpgradeLegacyIdentityAndDestinationProtection),
            test("test_slots_follow_subclass_and_retain_native_rules", 20,
                    TerminalEquipmentGameTests::testSlotsFollowSubclassAndRetainNativeRules),
            test("removed_modules_preserve_gear_and_reject_all_equipment_clicks", 20,
                    TerminalEquipmentGameTests::removedModulesPreserveGearAndRejectAllEquipmentClicks),
            test("shared_module_removal_preserves_both_armor_click_orders", 20,
                    TerminalEquipmentGameTests::sharedModuleRemovalPreservesBothArmorClickOrders),
            test("shared_module_removal_during_armor_drag_preserves_cursor", 20,
                    TerminalEquipmentGameTests::sharedModuleRemovalDuringArmorDragPreservesCursor),
            test("stale_armor_click_after_shared_module_removal_resets_drag", 20,
                    TerminalEquipmentGameTests::staleArmorClickAfterSharedModuleRemovalResetsDrag),
            test("shared_module_removal_prevents_pickup_all_from_disabled_equipment", 20,
                    TerminalEquipmentGameTests::sharedModuleRemovalPreventsPickupAllFromDisabledEquipment),
            test("shift_click_moves_equipment_to_inventory_and_inventory_to_me", 20,
                    TerminalEquipmentGameTests::shiftClickMovesEquipmentToInventoryAndInventoryToMe),
            test("offhand_terminal_host_cannot_be_moved_through_module", 20,
                    TerminalEquipmentGameTests::offhandTerminalHostCannotBeMovedThroughModule),
            test("optional_integration_recipes_load", 20,
                    MyoExperienceGameTests::optionalIntegrationRecipesLoad)
    );

    private MyoExperienceGameTests() {
    }

    public static void registerAll(BiConsumer<Identifier, GameTestInstance> register) {
        TESTS.stream()
                .filter(test -> !test.id().getPath().startsWith("wireless_")
                        || ModList.get().isLoaded("ae2wtlib"))
                .forEach(test -> test.register(register));
    }

    private static TestRegistration test(String path, int timeoutTicks, Consumer<GameTestHelper> action) {
        return new TestRegistration(Myotus.makeId(path), timeoutTicks, action);
    }

    public static void optionalIntegrationRecipesLoad(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var recipes = server.getRecipeManager().recipeMap();
        for (String modId : List.of("advanced_ae", "extendedae", "ae2cs", "ae2lt")) {
            if (!ModList.get().isLoaded(modId)) {
                continue;
            }
            var resources = server.getResourceManager().listResources("recipe/" + modId,
                    id -> id.getNamespace().equals(Myotus.MODID) && id.getPath().endsWith(".json"));
            boolean hasPearlRecipe = false;
            boolean hasBlockRecipe = false;
            for (Identifier resourceId : resources.keySet()) {
                String path = resourceId.getPath().substring("recipe/".length(),
                        resourceId.getPath().length() - ".json".length());
                var recipeId = Myotus.makeId(path);
                assertTrue(helper, recipes.byKey(ResourceKey.create(Registries.RECIPE, recipeId)) != null,
                        "Installed integration must load recipe " + recipeId);
                hasPearlRecipe |= path.endsWith("_charged_ender_pearl");
                hasBlockRecipe |= path.endsWith("_charged_ender_pearl_block");
            }
            assertTrue(helper, hasPearlRecipe && hasBlockRecipe,
                    "Installed integration must provide charged pearl and block recipes: " + modId);
        }
        if (ModList.get().isLoaded("ae2cs")) {
            var holder = recipes.byKey(ResourceKey.create(Registries.RECIPE,
                    Myotus.makeId("ae2cs/stonecutting/blank_pattern")));
            assertTrue(helper, holder != null && holder.value() instanceof StonecutterRecipe,
                    "AE2CS compat press recipe must be stonecutting");
            var recipe = (StonecutterRecipe) holder.value();
            var blankPress = server.registryAccess().lookupOrThrow(Registries.ITEM)
                    .getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("ae2cs:blank_print_press")));
            var input = new SingleRecipeInput(new ItemStack(blankPress));
            assertTrue(helper, recipe.matches(input, helper.getLevel()), "AE2CS blank print press must be accepted");
            assertTrue(helper, !recipe.input().test(AEItems.BLANK_PATTERN.stack()),
                    "AE2 blank pattern must not be accepted");
            assertTrue(helper, ItemStack.matches(recipe.assemble(input), new ItemStack(MyoItems.COMPAT_PRESS.get())),
                    "Stonecutting must produce one compat press");
        }
        helper.succeed();
    }

    public static void wirelessTerminalRecipesPreserveUpgradeSources(GameTestHelper helper) {
        if (!ModList.get().isLoaded("ae2wtlib")) {
            helper.succeed();
            return;
        }
        ItemStack crafting = wirelessTestTerminal(helper, "ae2:wireless_crafting_terminal",
                "12345678-abcd-1234-abcd-123456789012");
        ItemStack encoding = wirelessTestTerminal(helper, "ae2wtlib:wireless_pattern_encoding_terminal",
                "87654321-abcd-1234-abcd-123456789012");
        ItemStack combined = assembleWirelessRecipe(helper, "Combine", crafting, encoding);
        var combinedData = combined.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var combinedSources = combinedData.getListOrEmpty("myotus_terminal_upgrade_sources");
        assertEquals(helper, 2, combinedSources.size(), "Combine must retain both terminal identities");
        assertTrue(helper, combinedSources.contains(StringTag.valueOf(
                "ae2:wireless_crafting_terminal:12345678-abcd-1234-abcd-123456789012")),
                "Combine must retain the crafting terminal identity");
        assertTrue(helper, combinedSources.contains(StringTag.valueOf(
                "ae2wtlib:wireless_pattern_encoding_terminal:87654321-abcd-1234-abcd-123456789012")),
                "Combine must retain the encoding terminal identity");

        ItemStack access = wirelessTestTerminal(helper, "ae2wtlib:wireless_pattern_access_terminal",
                "11111111-abcd-1234-abcd-123456789012");
        ItemStack upgraded = assembleWirelessRecipe(helper, "Upgrade", combined, access);
        var upgradedData = upgraded.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var upgradedSources = upgradedData.getListOrEmpty("myotus_terminal_upgrade_sources");
        assertEquals(helper, 4, upgradedSources.size(), "Upgrade must retain ancestors and both current inputs");
        assertTrue(helper, upgradedSources.containsAll(combinedSources), "Upgrade must retain inherited sources");
        assertTrue(helper, upgradedSources.contains(StringTag.valueOf(
                "ae2wtlib:wireless_universal_terminal:"
                        + combinedData.read("myotus_terminal_storage_uuid", UUIDUtil.CODEC).orElseThrow())),
                "Upgrade must retain the input WUT's own storage identity");
        helper.succeed();
    }

    private static ItemStack wirelessTestTerminal(GameTestHelper helper, String id, String uuid) {
        var item = helper.getLevel().registryAccess().lookupOrThrow(Registries.ITEM)
                .getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse(id)));
        ItemStack stack = new ItemStack(item);
        CompoundTag data = new CompoundTag();
        data.store("myotus_terminal_storage_uuid", UUIDUtil.CODEC, UUID.fromString(uuid));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    public static void wirelessUpgradeMigrationReopenAndClone(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        ItemStack first = wirelessTestTerminal(helper, "ae2:wireless_crafting_terminal",
                "12345678-abcd-1234-abcd-123456789012");
        ItemStack second = wirelessTestTerminal(helper, "ae2wtlib:wireless_pattern_encoding_terminal",
                "87654321-abcd-1234-abcd-123456789012");
        var firstHost = new TestTerminalHost(player, first);
        var secondHost = new TestTerminalHost(player, second);
        String firstKey = TerminalUpgradeStorageKey.of(firstHost);
        String secondKey = TerminalUpgradeStorageKey.of(secondHost);
        var card = new ItemStack(MyoItems.MYOTUS_UPGRADE_CARD.get());
        new PlayerUpgradeContainer(player, firstKey).setItemDirect(4, card.copy());
        new PlayerUpgradeContainer(player, secondKey).setItemDirect(0, card.copy());
        ItemStack result = assembleWirelessRecipe(helper, "Combine", first, second);
        var host = new TestTerminalHost(player, result);
        String key = TerminalUpgradeStorageKey.of(host);
        var destination = new PlayerUpgradeContainer(player, host);
        assertTrue(helper, destination.getStackInSlot(0).getCount() == 1, "Source card must be installed");
        assertEquals(helper, 1, player.getInventory().countItem(card.getItem()),
                "Duplicate from the second source must be returned");
        assertTrue(helper, !player.getPersistentData().contains(firstKey)
                && !player.getPersistentData().contains(secondKey), "Both source inventories must be consumed");
        new PlayerUpgradeContainer(player, host);
        new PlayerUpgradeContainer(player, host);
        assertEquals(helper, 1, player.getInventory().countItem(card.getItem()), "Reopening must not duplicate cards");
        var clone = helper.makeMockServerPlayerInLevel();
        clone.restoreFrom(player, true);
        int before = clone.getInventory().countItem(card.getItem());
        var reopened = new PlayerUpgradeContainer(clone, new TestTerminalHost(clone, result));
        assertTrue(helper, ItemStack.matches(card, reopened.getStackInSlot(0)), "Clone must retain migrated contents");
        assertEquals(helper, before, clone.getInventory().countItem(card.getItem()), "Clone must not reimport sources");
        assertTrue(helper, clone.getPersistentData().contains(key), "Destination must never be consumed as a source");
        helper.succeed();
    }

    public static void wirelessUpgradeFullInventoryPreservesRawRemainders(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        ItemStack first = wirelessTestTerminal(helper, "ae2:wireless_crafting_terminal",
                "12345678-abcd-1234-abcd-123456789012");
        String sourceKey = TerminalUpgradeStorageKey.of(new TestTerminalHost(player, first));
        var source = new PlayerUpgradeContainer(player, sourceKey);
        var card = new ItemStack(MyoItems.MYOTUS_UPGRADE_CARD.get());
        source.setItemDirect(0, card.copy());
        source.setItemDirect(1, card.copy());
        CompoundTag unknown = new CompoundTag();
        unknown.putInt("Slot", 4);
        unknown.putString("id", "missing_addon:upgrade_card");
        unknown.putInt("count", 1);
        unknown.putString("opaque", "preserve exactly");
        player.getPersistentData().getListOrEmpty(sourceKey).add(unknown.copy());
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        ItemStack result = wirelessTestTerminal(helper, "ae2wtlib:wireless_universal_terminal",
                "11111111-abcd-1234-abcd-123456789012");
        WirelessTerminalUpgradeTransfer.prepareResult(result, List.of(first));
        var destination = new PlayerUpgradeContainer(player, new TestTerminalHost(player, result));
        var remaining = player.getPersistentData().getListOrEmpty(sourceKey);
        assertTrue(helper, remaining.size() == 2 && remaining.contains(unknown),
                "Full inventory must retain duplicate and unknown raw entry");
        assertTrue(helper, destination.getStackInSlot(0).getCount() == 1
                && destination.getStackInSlot(1).isEmpty(), "Duplicate card filter must stay enforced");
        assertEquals(helper, 0, player.getInventory().countItem(card.getItem()), "Full inventory must not receive cards");
        var clone = helper.makeMockServerPlayerInLevel();
        clone.restoreFrom(player, true);
        assertTrue(helper, remaining.equals(clone.getPersistentData().get(sourceKey)), "Clone must preserve raw remainder");
        clone.getInventory().setItem(0, ItemStack.EMPTY);
        new PlayerUpgradeContainer(clone, new TestTerminalHost(clone, result));
        assertEquals(helper, 1, clone.getInventory().countItem(card.getItem()), "Retry returns duplicate after space is freed");
        assertTrue(helper, clone.getPersistentData().getListOrEmpty(sourceKey).size() == 1
                && clone.getPersistentData().getListOrEmpty(sourceKey).contains(unknown), "Unknown raw data stays intact");
        helper.succeed();
    }

    public static void wirelessUpgradeLegacyIdentityAndDestinationProtection(GameTestHelper helper) {
        String uuid = "12345678-abcd-1234-abcd-123456789012";
        String sourceKey = "item:example.LegacyHost:ae2:wireless_crafting_terminal:" + uuid;
        var player = helper.makeMockServerPlayerInLevel();
        var card = new ItemStack(MyoItems.MYOTUS_UPGRADE_CARD.get());
        new PlayerUpgradeContainer(player, sourceKey).setItemDirect(0, card.copy());
        String unrelated = "item:example.OtherHost:ae2:wireless_crafting_terminal:87654321-abcd-1234-abcd-123456789012";
        new PlayerUpgradeContainer(player, unrelated).setItemDirect(0, card.copy());
        ItemStack legacy = wirelessTestTerminal(helper, "ae2wtlib:wireless_universal_terminal", uuid);
        var destination = new PlayerUpgradeContainer(player, new TestTerminalHost(player, legacy));
        assertTrue(helper, ItemStack.matches(card, destination.getStackInSlot(0)), "Own UUID must recover legacy key");
        assertTrue(helper, !player.getPersistentData().contains(sourceKey)
                && player.getPersistentData().contains(unrelated), "Only exact matching legacy identity is consumed");
        CompoundTag before = player.getPersistentData().copy();
        new PlayerUpgradeContainer(player, new TestTerminalHost(player, legacy));
        assertTrue(helper, before.equals(player.getPersistentData()), "Destination must not consume itself on reopen");

        var inheritedPlayer = helper.makeMockServerPlayerInLevel();
        new PlayerUpgradeContainer(inheritedPlayer, sourceKey).setItemDirect(0, card.copy());
        ItemStack upgraded = wirelessTestTerminal(helper, "ae2wtlib:wireless_universal_terminal",
                "11111111-abcd-1234-abcd-123456789012");
        WirelessTerminalUpgradeTransfer.prepareResult(upgraded, List.of(legacy));
        var inherited = new PlayerUpgradeContainer(inheritedPlayer, new TestTerminalHost(inheritedPlayer, upgraded));
        assertTrue(helper, ItemStack.matches(card, inherited.getStackInSlot(0))
                && !inheritedPlayer.getPersistentData().contains(sourceKey), "Inherited WUT UUID must recover old generic key");

        var blocked = helper.makeMockServerPlayerInLevel();
        new PlayerUpgradeContainer(blocked, sourceKey).setItemDirect(0, card.copy());
        var blockedHost = new TestTerminalHost(blocked, upgraded);
        ListTag missing = new ListTag();
        CompoundTag entry = new CompoundTag();
        entry.putString("id", "missing_addon:card");
        entry.putInt("count", 1);
        entry.putInt("Slot", 0);
        missing.add(entry);
        blocked.getPersistentData().put(TerminalUpgradeStorageKey.of(blockedHost), missing);
        before = blocked.getPersistentData().copy();
        new PlayerUpgradeContainer(blocked, blockedHost);
        assertTrue(helper, before.equals(blocked.getPersistentData()), "Undecodable destination must block migration overwrite");
        helper.succeed();
    }

    private static ItemStack assembleWirelessRecipe(GameTestHelper helper, String kind,
            ItemStack first, ItemStack second) {
        ItemStack firstBefore = first.copy();
        ItemStack secondBefore = second.copy();
        var input = CraftingInput.of(2, 1, List.of(first, second));
        var recipe = helper.getLevel().getServer().getRecipeManager().recipeMap()
                .getRecipesFor(RecipeType.CRAFTING, input, helper.getLevel())
                .filter(holder -> holder.value().getClass().getName()
                        .equals("de.mari_023.ae2wtlib.wut.recipe." + kind))
                .findFirst().orElseThrow(() -> new AssertionError("Missing WT " + kind + " recipe")).value();
        ItemStack result = recipe.assemble(input);
        ItemStack repeated = recipe.assemble(input);
        assertTrue(helper, ItemStack.matches(result, repeated), kind + " preview must be deterministic");
        assertTrue(helper, ItemStack.matches(firstBefore, first) && ItemStack.matches(secondBefore, second),
                kind + " must not mutate recipe inputs");
        assertTrue(helper, result.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .read("myotus_terminal_storage_uuid", UUIDUtil.CODEC).isPresent(),
                kind + " mixin must assign a stable output storage identity");
        return result;
    }

    public static void exposesStableExperienceIntegrationIds(GameTestHelper helper) {
        assertEquals(helper, "appex", MyotusAPI.experience().appliedModId(), "Applied Experienced mod id");
        assertEquals(helper, "appex:experience", MyotusAPI.experience().appliedAeKeyId(),
                "Applied Experienced AE key id");
        assertEquals(helper, "appex:experience_amount", MyotusAPI.experience().appliedAmountComponentId(),
                "Applied Experienced amount component id");
        assertEquals(helper, "fluid:xp", MyotusAPI.experience().fluidXpId(), "Fluid XP id");
        helper.succeed();
    }

    public static void vanillaLevelConversionsRoundTripBoundaryValues(GameTestHelper helper) {
        assertEquals(helper, 0L, MyotusAPI.experience().totalForLevel(0), "Level 0 total XP");
        assertEquals(helper, 7L, MyotusAPI.experience().totalForLevel(1), "Level 1 total XP");
        assertEquals(helper, 315L, MyotusAPI.experience().totalForLevel(15), "Level 15 total XP");
        assertEquals(helper, 352L, MyotusAPI.experience().totalForLevel(16), "Level 16 total XP");
        assertEquals(helper, 1395L, MyotusAPI.experience().totalForLevel(30), "Level 30 total XP");
        assertEquals(helper, 1628L, MyotusAPI.experience().totalForLevel(32), "Level 32 total XP");

        assertEquals(helper, 0, MyotusAPI.experience().levelForTotal(6), "6 XP is still level 0");
        assertEquals(helper, 1, MyotusAPI.experience().levelForTotal(7), "7 XP reaches level 1");
        assertEquals(helper, 31, MyotusAPI.experience().levelForTotal(1627), "1627 XP is level 31");
        assertEquals(helper, 32, MyotusAPI.experience().levelForTotal(1628), "1628 XP reaches level 32");
        assertEquals(helper, 120L, MyotusAPI.experience().intoLevel(1627), "XP progress within level 31");
        helper.succeed();
    }

    public static void anvilPriorityIncludesFluidXpOnlyWhenAvailable(GameTestHelper helper) {
        assertEquals(helper, List.of(PLAYER, APPLIED_EXPERIENCED_AMOUNT), MyotusAPI.experience().anvilSourcePriority(0),
                "No fluid XP should skip the fluid source");
        assertEquals(helper, List.of(PLAYER, FLUID_XP, APPLIED_EXPERIENCED_AMOUNT),
                MyotusAPI.experience().anvilSourcePriority(1), "Positive fluid XP should include the fluid source");
        assertEquals(helper, List.of(PLAYER, APPLIED_EXPERIENCED_AMOUNT),
                MyotusAPI.experience().anvilSourcePriority(false), "Explicit false should skip fluid XP");
        assertEquals(helper, List.of(PLAYER, FLUID_XP, APPLIED_EXPERIENCED_AMOUNT),
                MyotusAPI.experience().anvilSourcePriority(true), "Explicit true should include fluid XP");
        helper.succeed();
    }

    public static void myoExperienceUsesDefaultAnvilPriority(GameTestHelper helper) {
        ExperienceMath.MyoExperience experience = MyotusAPI.experience().plan(75,
                new ExperienceMath.ExperienceAmounts(30, 40, 50));

        assertTrue(helper, experience.enough(), "MyoExperience should be enough across all default sources");
        assertEquals(helper, 75L, experience.required(), "Required XP");
        assertEquals(helper, 120L, experience.available(), "Available XP");
        assertEquals(helper, 120L, experience.spendable(), "Spendable XP should include all default priority sources");
        assertEquals(helper, 30L, experience.player(), "Player XP should be exhausted first");
        assertEquals(helper, 40L, experience.fluidXp(), "Fluid XP should be exhausted second");
        assertEquals(helper, 5L, experience.appliedExperiencedAmount(),
                "Applied Experienced amount should pay the remainder");
        assertEquals(helper, 0L, experience.missing(), "Enough MyoExperience should not miss XP");
        assertEquals(helper, 40L, experience.used(FLUID_XP), "used(source) should match the source total");
        helper.succeed();
    }

    public static void myoExperienceSupportsCustomPriorityAndMissingExperience(GameTestHelper helper) {
        ExperienceMath.ExperienceAmounts available = new ExperienceMath.ExperienceAmounts(30, 40, 50);
        ExperienceMath.MyoExperience customExperience = MyotusAPI.experience().plan(75, available,
                List.of(APPLIED_EXPERIENCED_AMOUNT, FLUID_XP, PLAYER));
        assertTrue(helper, customExperience.enough(), "Custom priority experience should be enough");
        assertEquals(helper, 0L, customExperience.player(), "Custom priority should leave player XP untouched");
        assertEquals(helper, 25L, customExperience.fluidXp(), "Fluid XP should pay the custom-priority remainder");
        assertEquals(helper, 50L, customExperience.appliedExperiencedAmount(),
                "Applied Experienced amount should be consumed first by custom priority");

        ExperienceMath.MyoExperience missingExperience = MyotusAPI.experience().plan(75, available,
                List.of(PLAYER, FLUID_XP));
        assertTrue(helper, !missingExperience.enough(), "MyoExperience should be missing XP when priority excludes a needed source");
        assertEquals(helper, 120L, missingExperience.available(), "Available XP should include non-priority sources");
        assertEquals(helper, 70L, missingExperience.spendable(), "Spendable XP should include priority sources only");
        assertEquals(helper, 30L, missingExperience.player(), "Missing experience should consume player XP");
        assertEquals(helper, 40L, missingExperience.fluidXp(), "Missing experience should consume fluid XP");
        assertEquals(helper, 0L, missingExperience.appliedExperiencedAmount(),
                "Excluded source should not be consumed");
        assertEquals(helper, 5L, missingExperience.missing(), "Missing XP should equal the unpaid remainder");
        helper.succeed();
    }

    public static void vanillaAndApothicCostsStaySemanticallySeparate(GameTestHelper helper) {
        long vanillaCost = MyotusAPI.experience().vanillaAnvilCost(100, 30);
        long apothicCost = MyotusAPI.experience().apothicAnvilCost(30);

        assertEquals(helper, MyotusAPI.experience().totalForLevel(100)
                - MyotusAPI.experience().totalForLevel(70), vanillaCost,
                "Vanilla anvil cost should remove levels from the current player level");
        assertEquals(helper, MyotusAPI.experience().totalForLevel(30), apothicCost,
                "Apothic anvil cost should be the raw XP value of the displayed level cost");
        assertTrue(helper, vanillaCost > apothicCost, "High-level vanilla anvil cost should exceed Apothic cost");
        assertEquals(helper, 109L, MyotusAPI.experience().vanillaAnvilCost(30, 1, 0.5F),
                "Vanilla anvil cost should preserve the player's progress fraction");
        helper.succeed();
    }

    public static void apothicEnchantingAndLibraryCalculationsStaySeparate(GameTestHelper helper) {
        long level30Step = MyotusAPI.experience().toNextLevel(29);
        long level29Step = MyotusAPI.experience().toNextLevel(28);
        long level28Step = MyotusAPI.experience().toNextLevel(27);

        assertEquals(helper, level30Step - 1, MyotusAPI.experience().apothicEnchantingTableCost(30, 0),
                "Slot 0 should charge the level step cost minus one");
        assertEquals(helper, level30Step + level29Step - 1,
                MyotusAPI.experience().apothicEnchantingTableCost(30, 1),
                "Slot 1 should sum two descending level step costs minus one");
        assertEquals(helper, level30Step + level29Step + level28Step - 1,
                MyotusAPI.experience().apothicEnchantingTableCost(30, 2),
                "Slot 2 should sum three descending level step costs minus one");
        assertEquals(helper, 16L, MyotusAPI.experience().apothicLibraryPointsForLevel(5),
                "Apothic library points should double per enchantment level");
        assertTrue(helper, MyotusAPI.experience().apothicLibraryPointsForLevel(5)
                        != MyotusAPI.experience().totalForLevel(5),
                "Apothic library points must not be treated as raw vanilla XP");
        helper.succeed();
    }

    public static void ae2FluidAdapterUsesExplicitStorageUnitConversion(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        MutableStorage storage = new MutableStorage(water, 499);
        TrackingEnergySource energy = new TrackingEnergySource(10);
        ExperienceStorageAdapter adapter = fluidAdapter(water);

        assertEquals(helper, 1L, MyotusAPI.experience().stored(storage, adapter),
                "499 mB at 250 mB per XP should expose one complete XP");
        assertTrue(helper, MyotusAPI.experience().extractExact(energy, storage, IActionSource.empty(), 1, adapter),
                "One complete XP should be extracted");
        assertEquals(helper, 249L, storage.stored(water), "Partial storage units must remain after extraction");
        assertEquals(helper, 8.0, energy.stored(), "AE2 should charge two AE for 250 mB of fluid");
        assertEquals(helper, 1, storage.modulatedExtractions(), "Exact extraction should mutate storage once");
        assertEquals(helper, 1, energy.modulatedExtractions(), "Exact extraction should mutate energy once");
        helper.succeed();
    }

    public static void ae2SimulatedFluidExtractionIsSideEffectFree(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        MutableStorage storage = new MutableStorage(water, 500);
        TrackingEnergySource energy = new TrackingEnergySource(4);
        ExperienceStorageAdapter adapter = fluidAdapter(water);

        assertEquals(helper, 2L, MyotusAPI.experience().extract(energy, storage, IActionSource.empty(), 2,
                adapter, Actionable.SIMULATE), "Simulation should report the two extractable XP");
        assertEquals(helper, 500L, storage.stored(water), "Simulation must not mutate ME storage");
        assertEquals(helper, 4.0, energy.stored(), "Simulation must not mutate AE energy");
        assertEquals(helper, 0, storage.modulatedExtractions(), "Simulation must not modulate storage");
        assertEquals(helper, 0, energy.modulatedExtractions(), "Simulation must not modulate energy");
        helper.succeed();
    }

    public static void ae2ExactExtractionWithInsufficientEnergyIsAtomicBeforeModulation(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        MutableStorage storage = new MutableStorage(water, 500);
        TrackingEnergySource energy = new TrackingEnergySource(1);
        ExperienceStorageAdapter adapter = fluidAdapter(water);

        assertTrue(helper, !MyotusAPI.experience().extractExact(energy, storage, IActionSource.empty(), 2, adapter),
                "Exact extraction must fail when AE2 cannot power the full request");
        assertEquals(helper, 500L, storage.stored(water), "Failed preflight must leave ME storage unchanged");
        assertEquals(helper, 1.0, energy.stored(), "Failed preflight must leave AE energy unchanged");
        assertEquals(helper, 0, storage.modulatedExtractions(), "Failed preflight must not modulate storage");
        assertEquals(helper, 0, energy.modulatedExtractions(), "Failed preflight must not modulate energy");
        helper.succeed();
    }

    public static void ae2EnergySimulationIsCumulativeAcrossMatchingKeys(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        AEFluidKey lava = AEFluidKey.of(Fluids.LAVA);
        MutableStorage storage = new MutableStorage(water, 250, lava, 250);
        TrackingEnergySource energy = new TrackingEnergySource(3);
        ExperienceStorageAdapter adapter = MyotusAPI.experience().fluidStorage(
                key -> key.equals(water) || key.equals(lava), 250);

        assertEquals(helper, 1L, MyotusAPI.experience().extractable(energy, storage, IActionSource.empty(), adapter),
                "Three AE must not be reused for both fluid keys during one simulation");
        assertEquals(helper, 250L, storage.stored(water), "Cumulative simulation must leave water unchanged");
        assertEquals(helper, 250L, storage.stored(lava), "Cumulative simulation must leave lava unchanged");
        assertEquals(helper, 3.0, energy.stored(), "Cumulative simulation must leave backing energy unchanged");
        helper.succeed();
    }

    public static void ae2PlanningReleasesEnergyForIncompleteExperienceUnits(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        AEFluidKey lava = AEFluidKey.of(Fluids.LAVA);
        MutableStorage storage = new MutableStorage(water, 250, lava, 125);
        TrackingEnergySource energy = new TrackingEnergySource(1.5);
        ExperienceStorageAdapter fluid = fluidAdapter(water);
        ExperienceStorageAdapter applied = new ExperienceStorageAdapter(
                APPLIED_EXPERIENCED_AMOUNT, lava::equals, 125);
        List<ExperienceStorageAdapter> adapters = List.of(fluid, applied);

        assertEquals(helper, List.of(APPLIED_EXPERIENCED_AMOUNT, PLAYER),
                MyotusAPI.experience().availableAnvilSourcePriority(energy, storage, IActionSource.empty(),
                        FLUID_XP, adapters),
                "An incomplete fluid unit must not reserve energy needed by the next source");

        var payment = MyotusAPI.experience().planPayment(energy, storage, IActionSource.empty(),
                0, 1, List.of(FLUID_XP, APPLIED_EXPERIENCED_AMOUNT, PLAYER), adapters);
        assertTrue(helper, payment.enough(), "The second adapter should still be able to pay one XP");
        assertEquals(helper, 0L, payment.fluidXp(), "The underpowered fluid adapter must pay nothing");
        assertEquals(helper, 1L, payment.appliedExperiencedAmount(), "The next adapter should pay one XP");
        assertEquals(helper, 0L, payment.player(), "No player fallback should be needed");
        assertEquals(helper, 250L, storage.stored(water), "Planning must not mutate water storage");
        assertEquals(helper, 125L, storage.stored(lava), "Planning must not mutate lava storage");
        assertEquals(helper, 1.5, energy.stored(), "Planning must not consume backing AE power");
        assertEquals(helper, 2, storage.reportCalls, "Availability and planning should each request one full report");

        var player = helper.makeMockServerPlayerInLevel();
        player.getAbilities().instabuild = false;
        player.giveExperiencePoints(165);
        assertTrue(helper, MyotusAPI.experience().canConsume(new TrackingEnergySource(100), storage,
                IActionSource.empty(), player, 5, List.of(PLAYER, FLUID_XP, APPLIED_EXPERIENCED_AMOUNT), adapters),
                "A player-first payment must remain affordable with two positive network adapters");
        assertEquals(helper, 3, storage.reportCalls, "canConsume must share one report across both adapters");
        assertEquals(helper, 165L, MyotusAPI.experience().playerRaw(player), "Payment simulation must not debit XP");
        assertEquals(helper, 250L, storage.stored(water), "Payment simulation must not debit fluid storage");
        assertEquals(helper, 125L, storage.stored(lava), "Payment simulation must not debit the second adapter");
        helper.succeed();
    }

    @SuppressWarnings("removal")
    public static void ae2ConsumeDebitsNetworkAndServerPlayerExactly(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        MutableStorage storage = new MutableStorage(water, 250);
        TrackingEnergySource energy = new TrackingEnergySource(2);
        ExperienceStorageAdapter fluid = fluidAdapter(water);
        var player = helper.makeMockServerPlayerInLevel();
        player.getAbilities().instabuild = false;
        player.giveExperiencePoints(165);
        int initialScore = player.getScore();

        assertTrue(helper, MyotusAPI.experience().consume(energy, storage, IActionSource.empty(), player,
                15, List.of(FLUID_XP, PLAYER), List.of(fluid)),
                "One network XP and fourteen player XP should complete the payment");

        long expectedPlayerExperience = 151;
        int expectedLevel = MyotusAPI.experience().levelForTotal(expectedPlayerExperience);
        long expectedPoints = MyotusAPI.experience().intoLevel(expectedPlayerExperience);
        double expectedProgress = (double) expectedPoints / player.getXpNeededForNextLevel();
        assertEquals(helper, expectedPlayerExperience, MyotusAPI.experience().playerRaw(player),
                "Player raw XP should be debited exactly");
        assertEquals(helper, expectedLevel, player.experienceLevel, "Player level after debit");
        assertTrue(helper, Math.abs(expectedProgress - player.experienceProgress) < 0.000_001,
                "Player progress after debit: expected=" + expectedProgress
                        + ", actual=" + player.experienceProgress);
        assertEquals(helper, expectedPlayerExperience, player.totalExperience, "Player totalExperience after debit");
        assertEquals(helper, initialScore - 14, player.getScore(), "Player score should track the player XP debit");
        assertEquals(helper, 0L, storage.stored(water), "The network XP units should be extracted");
        assertEquals(helper, 0.0, energy.stored(), "The network extraction should consume exactly two AE");
        helper.succeed();
    }

    public static void ae2StorageKeysCannotBelongToMultipleExperienceSources(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        MutableStorage storage = new MutableStorage(water, 250);
        ExperienceStorageAdapter fluidAdapter = fluidAdapter(water);
        ExperienceStorageAdapter overlappingAppliedAdapter = new ExperienceStorageAdapter(
                APPLIED_EXPERIENCED_AMOUNT, water::equals, 250);

        boolean rejected = false;
        try {
            MyotusAPI.experience().planPayment(new TrackingEnergySource(10), storage, IActionSource.empty(),
                    0, 1, List.of(FLUID_XP, APPLIED_EXPERIENCED_AMOUNT),
                    List.of(fluidAdapter, overlappingAppliedAdapter));
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }

        assertTrue(helper, rejected, "An AE key matched by two source adapters must be rejected");
        var player = helper.makeMockServerPlayerInLevel();
        player.getAbilities().instabuild = false;
        player.giveExperiencePoints(165);
        rejected = false;
        try {
            MyotusAPI.experience().canConsume(new TrackingEnergySource(100), storage, IActionSource.empty(),
                    player, 5, List.of(PLAYER), List.of(fluidAdapter, overlappingAppliedAdapter));
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        assertTrue(helper, rejected, "A player-funded payment must still reject overlapping storage adapters");
        assertEquals(helper, 2, storage.reportCalls, "Each invalid operation must inspect only one full report");
        assertEquals(helper, 250L, storage.stored(water), "Adapter validation must not mutate storage");
        helper.succeed();
    }

    public static void sparseUpgradeSlotsRejectDuplicateCards(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var menu = new MEStorageMenu(MEStorageMenu.TYPE, 11, player.getInventory(), new TestTerminalHost(player));
        var slots = menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT);
        var card = new ItemStack(MyoItems.MYOTUS_UPGRADE_CARD.get());
        slots.get(4).set(card.copy());

        assertTrue(helper, slots.get(0).getItem().isEmpty(), "The first slot must be empty");
        assertTrue(helper, !slots.get(0).mayPlace(card.copy()),
                "A card after empty slots must still block insertion into the first slot");
        assertTrue(helper, slots.get(4).mayPlace(card.copy()),
                "The card must remain valid in its actual current slot");
        helper.succeed();
    }

    @SuppressWarnings("removal")
    public static void ae2StorageMenuAppliesTerminalUpgradeMixinContract(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var host = new TestTerminalHost(player);
        var menu = new MEStorageMenu(MEStorageMenu.TYPE, 1, player.getInventory(), host);
        var upgradeSlots = menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT);
        var card = MyoItems.MYOTUS_UPGRADE_CARD.get();
        var cardStack = new ItemStack(card);

        assertEquals(helper, MyotusConfig.SERVER.terminalUpgradeSlots.get().intValue(), upgradeSlots.size(),
                "MEStorageMenu mixin should add all Myotus upgrade slots");
        assertTrue(helper, !upgradeSlots.getFirst().mayPlace(new ItemStack(Items.STICK)),
                "A normal item must be rejected by the terminal upgrade slot");
        assertTrue(helper, upgradeSlots.getFirst().mayPlace(cardStack),
                "An ITerminalUpgradeCard must be accepted by the terminal upgrade slot");

        upgradeSlots.getFirst().set(cardStack);
        assertTrue(helper, !upgradeSlots.get(1).mayPlace(new ItemStack(card)),
                "A terminal must reject a duplicate card item");

        broadcastForEmbeddedPlayer(helper, menu);
        assertEquals(helper, 2, player.getInventory().countItem(Items.DIAMOND),
                "Insertion and first broadcast should dispatch one open and one tick callback");
        broadcastForEmbeddedPlayer(helper, menu);
        assertEquals(helper, 2, player.getInventory().countItem(Items.DIAMOND),
                "Repeated broadcasts in one game tick must be coalesced");

        List<ItemStack> installed = MyotusAPI.terminalUpgrades().installedUpgrades(menu);
        assertEquals(helper, 1, installed.size(), "Installed-upgrade API should omit empty slots");
        installed.getFirst().setCount(0);
        assertEquals(helper, 1, upgradeSlots.getFirst().getItem().getCount(),
                "Installed-upgrade API must return defensive stack copies");
        assertEquals(helper, 2, upgradeCallbackCount(upgradeSlots.getFirst().getItem()),
                "Open and tick callback data should be stored on the live card");

        var persistedMenu = new MEStorageMenu(MEStorageMenu.TYPE, 2, player.getInventory(), host);
        var persistedCard = persistedMenu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT).getFirst().getItem();
        assertEquals(helper, 2, upgradeCallbackCount(persistedCard),
                "A fresh menu should reload callback data from persistent player storage");
        assertEquals(helper, 2, player.getInventory().countItem(Items.DIAMOND),
                "Constructing a menu must not dispatch upgrade callbacks before its first broadcast");

        helper.runAfterDelay(1, () -> {
            broadcastForEmbeddedPlayer(helper, menu);
            assertEquals(helper, 3, player.getInventory().countItem(Items.DIAMOND),
                    "A later game tick should dispatch the next tick callback");
            menu.removed(player);
            assertEquals(helper, 4, player.getInventory().countItem(Items.DIAMOND),
                    "Closing the menu should dispatch one close callback");
            var reopenedMenu = new MEStorageMenu(MEStorageMenu.TYPE, 3, player.getInventory(), host);
            var reopenedCard = reopenedMenu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT).getFirst().getItem();
            assertEquals(helper, 4, upgradeCallbackCount(reopenedCard),
                    "Tick and close callback data should survive reopening the menu");
            helper.succeed();
        });
    }

    private record TestRegistration(Identifier id, int timeoutTicks, Consumer<GameTestHelper> action) {
        private void register(BiConsumer<Identifier, GameTestInstance> register) {
            register.accept(id, new MyoExperienceGameTestInstance(id, action, new TestData<>(
                    ENVIRONMENT,
                    STRUCTURE,
                    timeoutTicks,
                    0,
                    true,
                    Rotation.NONE,
                    false,
                    1,
                    1,
                    false,
                    0)));
        }
    }

    private static final class MyoExperienceGameTestInstance extends GameTestInstance {
        private static final MapCodec<MyoExperienceGameTestInstance> CODEC = RecordCodecBuilder.mapCodec(
                builder -> builder.group(
                        Identifier.CODEC.fieldOf("id").forGetter(MyoExperienceGameTestInstance::id),
                        TestData.CODEC.fieldOf("testData").forGetter(instance -> instance.info()))
                        .apply(builder, MyoExperienceGameTestInstance::new));
        private final Identifier id;
        private final Consumer<GameTestHelper> action;

        private MyoExperienceGameTestInstance(Identifier id, TestData<Holder<TestEnvironmentDefinition<?>>> info) {
            this(id, action(id), info);
        }

        private MyoExperienceGameTestInstance(Identifier id, Consumer<GameTestHelper> action,
                TestData<Holder<TestEnvironmentDefinition<?>>> info) {
            super(info);
            this.id = id;
            this.action = action;
        }

        private Identifier id() {
            return id;
        }

        @Override
        public void run(GameTestHelper helper) {
            action.accept(helper);
        }

        @Override
        public MapCodec<? extends GameTestInstance> codec() {
            return CODEC;
        }

        @Override
        protected MutableComponent typeDescription() {
            return Component.literal("Myotus " + id.getPath());
        }
    }

    private static Consumer<GameTestHelper> action(Identifier id) {
        return TESTS.stream()
                .filter(test -> test.id.equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown Myotus GameTest: " + id))
                .action();
    }

    public static void terminalUpgradesSurvivePlayerCloning(GameTestHelper helper) {
        String currentKey = "host:example.CurrentTerminal";
        var legacyKeys = List.of(
                "item:ae2wtlib:wireless_universal_terminal:12345678-abcd-1234-abcd-123456789012",
                "item:example.WirelessHost:example:wireless_terminal:87654321-abcd-1234-abcd-123456789012");
        for (boolean keepEverything : new boolean[] {false, true}) {
            var original = helper.makeMockServerPlayerInLevel();
            var target = helper.makeMockServerPlayerInLevel();
            var card = new ItemStack(MyoItems.MYOTUS_UPGRADE_CARD.get());
            card.set(DataComponents.CUSTOM_NAME, Component.literal("Persistent terminal card"));
            new PlayerUpgradeContainer(original, currentKey).setItemDirect(4, card.copy());
            var saved = original.getPersistentData().get(currentKey);
            assertTrue(helper, saved != null, "Installing a card must save the current inventory");
            for (String key : legacyKeys) {
                // These saved terminals are never opened on the old player.
                original.getPersistentData().put(key, saved.copy());
            }
            original.getPersistentData().putString("othermod:unrelated", "not a terminal");

            target.restoreFrom(original, keepEverything);

            for (String key : List.of(currentKey, legacyKeys.get(0), legacyKeys.get(1))) {
                assertTrue(helper, original.getPersistentData().get(key) != target.getPersistentData().get(key),
                        "Cloned terminal NBT must not share the old player's mutable data");
                var reopened = new PlayerUpgradeContainer(target, key);
                assertTrue(helper, ItemStack.matches(card, reopened.getStackInSlot(4)),
                        "Current and unopened legacy cards must survive death and End-return cloning");
                reopened.setItemDirect(4, ItemStack.EMPTY);
                assertTrue(helper, ItemStack.matches(card,
                                new PlayerUpgradeContainer(original, key).getStackInSlot(4)),
                        "Removing a cloned card must not mutate the old player's saved inventory");
            }
            assertTrue(helper, !target.getPersistentData().contains("othermod:unrelated"),
                    "Cloning terminal upgrades must not copy other root data");
        }
        helper.succeed();
    }

    private static int upgradeCallbackCount(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag()
                .getInt("myotus_test_callbacks")
                .orElse(0);
    }

    private static void broadcastForEmbeddedPlayer(GameTestHelper helper, MEStorageMenu menu) {
        try {
            menu.broadcastChanges();
        } catch (RuntimeException error) {
            String message = error.getMessage();
            assertTrue(helper, message != null && message.contains("may not be sent to the client"),
                    "Unexpected MEStorageMenu broadcast failure: " + error);
        }
    }

    public static void mixedFluidRatesPreserveExactDebitsAndRemainders(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        AEFluidKey lava = AEFluidKey.of(Fluids.LAVA);
        var adapter = new ExperienceStorageAdapter(FLUID_XP,
                key -> key.equals(water) || key.equals(lava), key -> key.equals(water) ? 20L : 1L);
        var storage = new MutableStorage(water, 40, lava, 3);
        assertEquals(helper, 5L, MyotusAPI.experience().stored(storage, adapter),
                "Different rates must be converted before adding raw XP");
        assertTrue(helper, MyotusAPI.experience().extractExact(new TrackingEnergySource(100), storage,
                IActionSource.empty(), 5, adapter), "Mixed rates should pay their full raw XP balance");
        assertEquals(helper, 0L, storage.stored(water), "Two XP must debit forty mB of the twenty-rate fluid");
        assertEquals(helper, 0L, storage.stored(lava), "Three XP must debit three mB of the one-rate fluid");

        var partial = new MutableStorage(water, 19, lava, 1);
        var energy = new TrackingEnergySource(100);
        assertEquals(helper, 1L, MyotusAPI.experience().stored(partial, adapter),
                "Nineteen mB must not inflate the one-rate fluid balance");
        assertTrue(helper, !MyotusAPI.experience().extractExact(energy, partial, IActionSource.empty(), 2, adapter),
                "Insufficient mixed XP must fail before any modulation");
        assertEquals(helper, 19L, partial.stored(water), "Failed payment must preserve partial fluid");
        assertEquals(helper, 1L, partial.stored(lava), "Failed payment must preserve complete fluid");
        assertEquals(helper, 100.0, energy.stored(), "Failed payment must preserve energy");
        assertTrue(helper, MyotusAPI.experience().extractExact(energy, partial, IActionSource.empty(), 1, adapter),
                "The one-rate fluid must remain independently spendable");
        assertEquals(helper, 19L, partial.stored(water), "Successful payment must preserve incomplete XP");
        assertEquals(helper, 0L, partial.stored(lava), "Only the complete XP group should be consumed");
        helper.succeed();
    }

    public static void fluidRemaindersPoolOnlyWithinEqualRates(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        AEFluidKey lava = AEFluidKey.of(Fluids.LAVA);
        var sameRate = new ExperienceStorageAdapter(FLUID_XP,
                key -> key.equals(water) || key.equals(lava), key -> 20L);
        var pooled = new MutableStorage(water, 10, lava, 10);
        assertEquals(helper, 1L, MyotusAPI.experience().stored(pooled, sameRate),
                "Two half units with the same rate must still pool");
        assertTrue(helper, MyotusAPI.experience().extractExact(new TrackingEnergySource(100), pooled,
                IActionSource.empty(), 1, sameRate), "Equal-rate remainders must pay one complete XP");
        assertEquals(helper, 0L, pooled.stored(water), "Equal-rate pooling must debit the first remainder");
        assertEquals(helper, 0L, pooled.stored(lava), "Equal-rate pooling must debit the second remainder");

        var differentRates = new ExperienceStorageAdapter(FLUID_XP,
                key -> key.equals(water) || key.equals(lava), key -> key.equals(water) ? 20L : 2L);
        var separate = new MutableStorage(water, 10, lava, 1);
        var energy = new TrackingEnergySource(100);
        assertEquals(helper, 0L, MyotusAPI.experience().stored(separate, differentRates),
                "Fractional XP from different rates must not pool");
        assertTrue(helper, !MyotusAPI.experience().extractExact(energy, separate, IActionSource.empty(),
                1, differentRates), "Different-rate fractions must not pay a complete XP");
        assertEquals(helper, 10L, separate.stored(water), "Unavailable first fraction must remain stored");
        assertEquals(helper, 1L, separate.stored(lava), "Unavailable second fraction must remain stored");
        assertEquals(helper, 100.0, energy.stored(), "Unavailable fractions must not consume energy");
        helper.succeed();
    }

    public static void mixedRateSimulationReleasesIncompleteEnergyReservations(GameTestHelper helper) {
        AEFluidKey water = AEFluidKey.of(Fluids.WATER);
        AEFluidKey lava = AEFluidKey.of(Fluids.LAVA);
        for (AEFluidKey expensive : List.of(water, lava)) {
            AEFluidKey cheap = expensive.equals(water) ? lava : water;
            var adapter = new ExperienceStorageAdapter(FLUID_XP,
                    key -> key.equals(water) || key.equals(lava), key -> key.equals(expensive) ? 250L : 125L);
            var storage = new MutableStorage(expensive, 250, cheap, 125);
            var energy = new TrackingEnergySource(1.5);
            assertEquals(helper, 1L, MyotusAPI.experience().extractable(energy, storage, IActionSource.empty(), adapter),
                    "An underpowered group must release its reservation for the affordable group");
            assertTrue(helper, !MyotusAPI.experience().extractExact(energy, storage, IActionSource.empty(), 2, adapter),
                    "Rate groups must not reuse the same energy budget");
            assertEquals(helper, 250L, storage.stored(expensive), "Simulation must preserve expensive fluid");
            assertEquals(helper, 125L, storage.stored(cheap), "Simulation must preserve cheap fluid");
            assertEquals(helper, 1.5, energy.stored(), "Simulation and failed preflight must preserve energy");
            assertTrue(helper, MyotusAPI.experience().extractExact(energy, storage, IActionSource.empty(), 1, adapter),
                    "The affordable rate group should pay even after an incomplete first group");
            assertEquals(helper, 250L, storage.stored(expensive), "Underpowered fluid must remain untouched");
            assertEquals(helper, 0L, storage.stored(cheap), "Affordable fluid must supply one XP");
            assertEquals(helper, 0.5, energy.stored(), "Only one AE should be spent on the complete group");
        }
        helper.succeed();
    }

    public static void configuredFluidRatesRecognizeTagsAndExplicitIds(GameTestHelper helper) {
        var config = MyotusConfig.SERVER;
        int originalRate = config.defaultFluidMbPerExperience.get();
        var originalOverrides = config.fluidMbPerExperienceOverrides.get();
        try {
            config.defaultFluidMbPerExperience.set(20);
            config.fluidMbPerExperienceOverrides.set(List.of("minecraft:lava=1", "minecraft:stick=1"));
            config.defaultFluidMbPerExperience.clearCache();
            config.fluidMbPerExperienceOverrides.clearCache();
            AEFluidKey water = AEFluidKey.of(Fluids.WATER);
            AEFluidKey lava = AEFluidKey.of(Fluids.LAVA);
            assertTrue(helper, MyotusAPI.experience().isXpFluid(water), "The test-only XP tag must contain water");
            assertTrue(helper, !MyotusAPI.experience().isXpFluid(lava), "The exception fixture must lack an XP tag");
            assertTrue(helper, !MyotusAPI.experience().matchesSource(AEItemKey.of(Items.STICK), FLUID_XP),
                    "A listed ID must not recognize a non-fluid key");
            var snapshot = MyotusAPI.experience().configuredFluidStorage();
            var storage = new MutableStorage(water, 40, lava, 1);
            assertEquals(helper, 3L, MyotusAPI.experience().stored(storage, FLUID_XP),
                    "Default calls must combine tagged twenty-rate fluid with an untagged one-rate exception");
            assertTrue(helper, MyotusAPI.experience().extractExact(new TrackingEnergySource(100), storage,
                    IActionSource.empty(), 3, FLUID_XP), "Default extraction must use server-configured rates");
            assertEquals(helper, 0L, storage.stored(water), "Default extraction must debit the tagged fluid exactly");
            assertEquals(helper, 0L, storage.stored(lava), "Default extraction must debit the exception exactly");

            config.defaultFluidMbPerExperience.set(40);
            config.fluidMbPerExperienceOverrides.set(List.of("minecraft:lava=2"));
            config.defaultFluidMbPerExperience.clearCache();
            config.fluidMbPerExperienceOverrides.clearCache();
            var changed = new MutableStorage(water, 40, lava, 2);
            assertEquals(helper, 2L, MyotusAPI.experience().stored(changed, FLUID_XP),
                    "A new default API call must snapshot changed server settings");
            assertEquals(helper, 4L, MyotusAPI.experience().stored(changed, snapshot),
                    "An existing configured adapter must retain its original immutable rates");
        } finally {
            config.defaultFluidMbPerExperience.set(originalRate);
            config.fluidMbPerExperienceOverrides.set(originalOverrides);
            config.defaultFluidMbPerExperience.clearCache();
            config.fluidMbPerExperienceOverrides.clearCache();
        }
        helper.succeed();
    }

    private static ExperienceStorageAdapter fluidAdapter(AEFluidKey key) {
        return MyotusAPI.experience().fluidStorage(key::equals, 250);
    }

    private static void assertTrue(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    private static void assertEquals(GameTestHelper helper, long expected, long actual, String message) {
        helper.assertTrue(expected == actual, message + ": expected=" + expected + ", actual=" + actual);
    }

    private static void assertEquals(GameTestHelper helper, int expected, int actual, String message) {
        helper.assertTrue(expected == actual, message + ": expected=" + expected + ", actual=" + actual);
    }

    private static void assertEquals(GameTestHelper helper, double expected, double actual, String message) {
        helper.assertTrue(Double.compare(expected, actual) == 0,
                message + ": expected=" + expected + ", actual=" + actual);
    }

    private static void assertEquals(GameTestHelper helper, Object expected, Object actual, String message) {
        helper.assertTrue(expected.equals(actual), message + ": expected=" + expected + ", actual=" + actual);
    }

    private static final class TrackingEnergySource implements IEnergySource {
        private double stored;
        private int modulatedExtractions;

        private TrackingEnergySource(double stored) {
            this.stored = stored;
        }

        @Override
        public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) {
            double extracted = Math.min(amount, stored);
            if (mode == Actionable.MODULATE) {
                stored -= extracted;
                modulatedExtractions++;
            }
            return extracted;
        }

        private double stored() {
            return stored;
        }

        private int modulatedExtractions() {
            return modulatedExtractions;
        }
    }

    private static final class MutableStorage implements MEStorage {
        private int reportCalls;
        private final Map<AEKey, Long> storedByKey = new LinkedHashMap<>();
        private int modulatedExtractions;

        private MutableStorage(AEKey key, long stored) {
            storedByKey.put(key, stored);
        }

        private MutableStorage(AEKey firstKey, long firstStored, AEKey secondKey, long secondStored) {
            storedByKey.put(firstKey, firstStored);
            storedByKey.put(secondKey, secondStored);
        }

        private long stored(AEKey key) {
            return storedByKey.getOrDefault(key, 0L);
        }

        private int modulatedExtractions() {
            return modulatedExtractions;
        }

        @Override
        public long extract(AEKey requestedKey, long amount, Actionable mode, IActionSource source) {
            long stored = stored(requestedKey);
            long extracted = Math.min(amount, stored);
            if (mode == Actionable.MODULATE) {
                storedByKey.put(requestedKey, stored - extracted);
                modulatedExtractions++;
            }
            return extracted;
        }

        @Override
        public KeyCounter getAvailableStacks() {
            reportCalls++;
            KeyCounter counter = new KeyCounter();
            for (var entry : storedByKey.entrySet()) {
                if (entry.getValue() > 0) {
                    counter.add(entry.getKey(), entry.getValue());
                }
            }
            return counter;
        }

        @Override
        public Component getDescription() {
            return Component.literal("Myotus GameTest storage");
        }
    }

    private static final class TestTerminalHost extends ItemMenuHost<Item> implements ITerminalHost {
        private final MEStorage storage = new MutableStorage(AEFluidKey.of(Fluids.WATER), 0);
        private final IConfigManager configManager = IConfigManager.builder(() -> {}).build();

        private TestTerminalHost(Player player) {
            this(player, new ItemStack(Items.STICK));
        }

        private TestTerminalHost(Player player, ItemStack stack) {
            super(stack.getItem(), player, MenuLocators.forStack(stack));
        }

        @Override
        public MEStorage getInventory() {
            return storage;
        }

        @Override
        public ILinkStatus getLinkStatus() {
            return ILinkStatus.ofDisconnected();
        }

        @Override
        public IConfigManager getConfigManager() {
            return configManager;
        }

        @Override
        public void returnToMainMenu(Player player, ISubMenu subMenu) {
        }

        @Override
        public ItemStack getMainMenuIcon() {
            return ItemStack.EMPTY;
        }

    }

}
