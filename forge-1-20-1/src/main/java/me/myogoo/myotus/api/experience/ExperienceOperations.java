package me.myogoo.myotus.api.experience;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import me.myogoo.myotus.config.MyotusServerConfig;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/** Storage simulation, extraction and payment implementation for the public experience API. */
@ApiStatus.Internal
public final class ExperienceOperations {
    private static final ExperienceStorageAdapter APPLIED_EXPERIENCED_STORAGE = new ExperienceStorageAdapter(
            ExperienceMath.ExperienceSource.APPLIED_EXPERIENCED_AMOUNT,
            ExperienceOperations::isAppliedExperiencedKey,
            1);

    public ExperienceStorageAdapter appliedExperiencedStorage() {
        return APPLIED_EXPERIENCED_STORAGE;
    }

    public ExperienceStorageAdapter fluidStorage(Predicate<AEKey> matcher, long storageUnitsPerExperience) {
        Objects.requireNonNull(matcher, "matcher");
        return new ExperienceStorageAdapter(ExperienceMath.ExperienceSource.FLUID_XP,
                key -> key instanceof AEFluidKey && matcher.test(key), storageUnitsPerExperience);
    }

    public ExperienceStorageAdapter taggedFluidStorage(long storageUnitsPerExperience) {
        return fluidStorage(this::isXpFluid, storageUnitsPerExperience);
    }

    public ExperienceStorageAdapter configuredFluidStorage() {
        var rates = MyotusServerConfig.getExperienceFluidRates();
        return new ExperienceStorageAdapter(ExperienceMath.ExperienceSource.FLUID_XP,
                key -> key instanceof AEFluidKey
                        && (rates.overrides().containsKey(key.getId().toString()) || isXpFluid(key)),
                key -> rates.rate(key.getId().toString()));
    }

    public boolean hasNetworkSource(MEStorage storage, ExperienceMath.ExperienceSource source) {
        ExperienceStorageAdapter adapter = defaultStorageAdapter(source);
        return adapter != null && hasNetworkSource(storage, adapter);
    }

    public boolean hasNetworkSource(MEStorage storage, ExperienceStorageAdapter adapter) {
        Objects.requireNonNull(adapter, "adapter");
        if (storage == null) {
            return false;
        }

        return stored(storage, adapter) > 0;
    }

    public List<ExperienceMath.ExperienceSource> availableAnvilSourcePriority(IEnergySource energySource,
            MEStorage storage, IActionSource actionSource, ExperienceMath.ExperienceSource selectedSource) {
        return availableAnvilSourcePriority(energySource, storage, actionSource, selectedSource,
                defaultStorageAdapters());
    }

    public List<ExperienceMath.ExperienceSource> availableAnvilSourcePriority(IEnergySource energySource,
            MEStorage storage, IActionSource actionSource, ExperienceMath.ExperienceSource selectedSource,
            List<ExperienceStorageAdapter> storageAdapters) {
        Objects.requireNonNull(selectedSource, "selectedSource");
        Map<ExperienceMath.ExperienceSource, ExperienceStorageAdapter> adapters = adaptersBySource(storageAdapters);
        storage = snapshotStorage(storage);
        validateDisjointStorageAdapters(storage, adapters);

        var priority = new ArrayList<ExperienceMath.ExperienceSource>();
        var simulationEnergy = new CumulativeSimulatingEnergySource(energySource);
        if (selectedSource == ExperienceMath.ExperienceSource.PLAYER) {
            priority.add(ExperienceMath.ExperienceSource.PLAYER);
            addExtractableNetworkSource(priority, simulationEnergy, storage, actionSource,
                    adapters.get(ExperienceMath.ExperienceSource.APPLIED_EXPERIENCED_AMOUNT));
            addExtractableNetworkSource(priority, simulationEnergy, storage, actionSource,
                    adapters.get(ExperienceMath.ExperienceSource.FLUID_XP));
        } else {
            addExtractableNetworkSource(priority, simulationEnergy, storage, actionSource,
                    adapters.get(selectedSource));
            addExtractableNetworkSource(priority, simulationEnergy, storage, actionSource,
                    adapters.get(selectedSource == ExperienceMath.ExperienceSource.APPLIED_EXPERIENCED_AMOUNT
                            ? ExperienceMath.ExperienceSource.FLUID_XP
                            : ExperienceMath.ExperienceSource.APPLIED_EXPERIENCED_AMOUNT));
            priority.add(ExperienceMath.ExperienceSource.PLAYER);
        }
        return List.copyOf(priority);
    }

    public long playerRaw(Player player) {
        Objects.requireNonNull(player, "player");
        int needed = player.getXpNeededForNextLevel();
        int pointsIntoLevel = Mth.clamp(Math.round(player.experienceProgress * needed), 0,
                Math.max(0, needed - 1));
        return Math.addExact(ExperienceMath.totalExperienceForLevel(player.experienceLevel), pointsIntoLevel);
    }

    public ExperienceMath.MyoExperience planPayment(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, Player player, long requiredExperience,
            List<ExperienceMath.ExperienceSource> sourcePriority) {
        return planPayment(energySource, storage, actionSource, playerRaw(player),
                requiredExperience, sourcePriority);
    }

    public ExperienceMath.MyoExperience planPayment(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, long playerExperience, long requiredExperience,
            List<ExperienceMath.ExperienceSource> sourcePriority) {
        return planPayment(energySource, storage, actionSource, playerExperience, requiredExperience,
                sourcePriority, defaultStorageAdapters());
    }

    public ExperienceMath.MyoExperience planPayment(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, Player player, long requiredExperience,
            List<ExperienceMath.ExperienceSource> sourcePriority,
            List<ExperienceStorageAdapter> storageAdapters) {
        return planPayment(energySource, storage, actionSource, playerRaw(player), requiredExperience,
                sourcePriority, storageAdapters);
    }

    public ExperienceMath.MyoExperience planPayment(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, long playerExperience, long requiredExperience,
            List<ExperienceMath.ExperienceSource> sourcePriority,
            List<ExperienceStorageAdapter> storageAdapters) {
        Map<ExperienceMath.ExperienceSource, ExperienceStorageAdapter> adapters = adaptersBySource(storageAdapters);
        storage = snapshotStorage(storage);
        validateDisjointStorageAdapters(storage, adapters);
        return planPayment(energySource, storage, actionSource, playerExperience, requiredExperience,
                sourcePriority, adapters);
    }

    private ExperienceMath.MyoExperience planPayment(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, long playerExperience, long requiredExperience,
            List<ExperienceMath.ExperienceSource> sourcePriority,
            Map<ExperienceMath.ExperienceSource, ExperienceStorageAdapter> adapters) {
        var networkAmounts = extractableByPriority(energySource, storage, actionSource, sourcePriority, adapters);
        return ExperienceMath.planConsumption(requiredExperience,
                new ExperienceMath.ExperienceAmounts(
                        playerExperience,
                        networkAmounts.get(ExperienceMath.ExperienceSource.FLUID_XP),
                        networkAmounts.get(ExperienceMath.ExperienceSource.APPLIED_EXPERIENCED_AMOUNT)),
                sourcePriority);
    }

    private Map<ExperienceMath.ExperienceSource, Long> extractableByPriority(IEnergySource energySource,
            MEStorage storage, IActionSource actionSource, List<ExperienceMath.ExperienceSource> sourcePriority,
            Map<ExperienceMath.ExperienceSource, ExperienceStorageAdapter> adapters) {
        var amounts = new EnumMap<ExperienceMath.ExperienceSource, Long>(ExperienceMath.ExperienceSource.class);
        amounts.put(ExperienceMath.ExperienceSource.FLUID_XP, 0L);
        amounts.put(ExperienceMath.ExperienceSource.APPLIED_EXPERIENCED_AMOUNT, 0L);

        var prioritySources = orderedUniqueSources(sourcePriority);
        var simulationEnergy = new CumulativeSimulatingEnergySource(energySource);
        for (var source : prioritySources) {
            ExperienceStorageAdapter adapter = adapters.get(source);
            if (adapter != null) {
                amounts.put(source, extractableAndReserveComplete(
                        simulationEnergy, storage, actionSource, adapter));
            }
        }

        for (var source : List.of(ExperienceMath.ExperienceSource.FLUID_XP,
                ExperienceMath.ExperienceSource.APPLIED_EXPERIENCED_AMOUNT)) {
            if (!prioritySources.contains(source)) {
                ExperienceStorageAdapter adapter = adapters.get(source);
                amounts.put(source, adapter == null ? 0 : extractable(energySource, storage, actionSource, adapter));
            }
        }
        return amounts;
    }

    public boolean canConsume(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
            Player player, long requiredExperience, List<ExperienceMath.ExperienceSource> sourcePriority) {
        return canConsume(energySource, storage, actionSource, player, requiredExperience, sourcePriority,
                defaultStorageAdapters());
    }

    public boolean canConsume(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
            Player player, long requiredExperience, List<ExperienceMath.ExperienceSource> sourcePriority,
            List<ExperienceStorageAdapter> storageAdapters) {
        Objects.requireNonNull(player, "player");
        requireNonNegative(requiredExperience, "requiredExperience");
        orderedUniqueSources(sourcePriority);
        Map<ExperienceMath.ExperienceSource, ExperienceStorageAdapter> adapters = adaptersBySource(storageAdapters);
        storage = snapshotStorage(storage);
        validateDisjointStorageAdapters(storage, adapters);
        if (player.getAbilities().instabuild) {
            return true;
        }
        var payment = planPayment(energySource, storage, actionSource, playerRaw(player), requiredExperience,
                sourcePriority, adapters);
        if (payment.player() > Integer.MAX_VALUE) {
            return false;
        }
        return payment.enough() && canExtractPlannedStorage(energySource, storage, actionSource, payment,
                sourcePriority, adapters);
    }

    public boolean consume(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
            Player player, long requiredExperience, List<ExperienceMath.ExperienceSource> sourcePriority) {
        return consume(energySource, storage, actionSource, player, requiredExperience, sourcePriority,
                defaultStorageAdapters());
    }

    public boolean consume(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
            Player player, long requiredExperience, List<ExperienceMath.ExperienceSource> sourcePriority,
            List<ExperienceStorageAdapter> storageAdapters) {
        Objects.requireNonNull(player, "player");
        requireNonNegative(requiredExperience, "requiredExperience");
        orderedUniqueSources(sourcePriority);
        Map<ExperienceMath.ExperienceSource, ExperienceStorageAdapter> adapters = adaptersBySource(storageAdapters);
        storage = snapshotStorage(storage);
        validateDisjointStorageAdapters(storage, adapters);
        if (!(player instanceof ServerPlayer serverPlayer) || player.level().isClientSide()) {
            return false;
        }
        if (player.getAbilities().instabuild) {
            return true;
        }

        var payment = planPayment(energySource, storage, actionSource, playerRaw(player), requiredExperience,
                sourcePriority, adapters);
        PlayerExperienceDebit playerDebit = preparePlayerDebit(serverPlayer, payment.player());
        if (!payment.enough() || !canExtractPlannedStorage(energySource, storage, actionSource, payment,
                sourcePriority, adapters) || playerDebit == null) {
            return false;
        }

        for (var source : orderedUniqueSources(sourcePriority)) {
            if (source == ExperienceMath.ExperienceSource.PLAYER) {
                continue;
            }
            long amount = payment.used(source);
            ExperienceStorageAdapter adapter = adapters.get(source);
            if (amount > 0 && (adapter == null
                    || !extractExact(energySource, storage, actionSource, amount, adapter))) {
                return false;
            }
        }

        applyPlayerDebit(serverPlayer, playerDebit);
        return true;
    }

    private void addExtractableNetworkSource(List<ExperienceMath.ExperienceSource> sources,
            IEnergySource energySource, MEStorage storage, IActionSource actionSource,
            ExperienceStorageAdapter adapter) {
        if (adapter == null || sources.contains(adapter.source())) {
            return;
        }
        if (extractableAndReserveComplete(energySource, storage, actionSource, adapter) > 0) {
            sources.add(adapter.source());
        }
    }

    private long extractableAndReserveComplete(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, ExperienceStorageAdapter adapter) {
        if (!(energySource instanceof CumulativeSimulatingEnergySource cumulativeEnergy)) {
            return extractable(energySource, storage, actionSource, adapter);
        }

        double checkpoint = cumulativeEnergy.checkpoint();
        long completeExperience = extractable(cumulativeEnergy, storage, actionSource, adapter);
        cumulativeEnergy.restore(checkpoint);
        if (completeExperience == 0) {
            return 0;
        }
        if (!canExtract(cumulativeEnergy, storage, actionSource, completeExperience, adapter)) {
            cumulativeEnergy.restore(checkpoint);
            return 0;
        }
        return completeExperience;
    }

    private boolean canExtractPlannedStorage(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, ExperienceMath.MyoExperience payment,
            List<ExperienceMath.ExperienceSource> sourcePriority,
            Map<ExperienceMath.ExperienceSource, ExperienceStorageAdapter> adapters) {
        IEnergySource simulationEnergy = new CumulativeSimulatingEnergySource(energySource);
        for (var source : orderedUniqueSources(sourcePriority)) {
            long amount = payment.used(source);
            ExperienceStorageAdapter adapter = adapters.get(source);
            if (source != ExperienceMath.ExperienceSource.PLAYER && amount > 0 && (adapter == null
                    || !canExtract(simulationEnergy, storage, actionSource, amount, adapter))) {
                return false;
            }
        }
        return true;
    }

    private Map<ExperienceMath.ExperienceSource, ExperienceStorageAdapter> adaptersBySource(
            List<ExperienceStorageAdapter> storageAdapters) {
        Objects.requireNonNull(storageAdapters, "storageAdapters");
        var adapters = new EnumMap<ExperienceMath.ExperienceSource, ExperienceStorageAdapter>(
                ExperienceMath.ExperienceSource.class);
        for (ExperienceStorageAdapter adapter : storageAdapters) {
            Objects.requireNonNull(adapter, "storageAdapters contains null");
            if (adapters.putIfAbsent(adapter.source(), adapter) != null) {
                throw new IllegalArgumentException("Duplicate storage adapter for " + adapter.source());
            }
        }
        return adapters;
    }

    private void validateDisjointStorageAdapters(MEStorage storage,
            Map<ExperienceMath.ExperienceSource, ExperienceStorageAdapter> adapters) {
        if (storage == null || adapters.size() < 2) {
            return;
        }
        for (var entry : storage.getAvailableStacks()) {
            if (entry.getLongValue() <= 0) {
                continue;
            }
            ExperienceMath.ExperienceSource matchedSource = null;
            for (ExperienceStorageAdapter adapter : adapters.values()) {
                if (!adapter.matches(entry.getKey())) {
                    continue;
                }
                if (matchedSource != null) {
                    throw new IllegalArgumentException("AE storage key " + entry.getKey().getId()
                            + " matches multiple experience adapters: " + matchedSource + " and "
                            + adapter.source());
                }
                matchedSource = adapter.source();
            }
        }
    }

    private List<ExperienceStorageAdapter> defaultStorageAdapters() {
        return List.of(APPLIED_EXPERIENCED_STORAGE, configuredFluidStorage());
    }

    private ExperienceStorageAdapter defaultStorageAdapter(ExperienceMath.ExperienceSource source) {
        Objects.requireNonNull(source, "source");
        return switch (source) {
            case APPLIED_EXPERIENCED_AMOUNT -> APPLIED_EXPERIENCED_STORAGE;
            case FLUID_XP -> configuredFluidStorage();
            case PLAYER -> null;
        };
    }

    private List<ExperienceMath.ExperienceSource> orderedUniqueSources(
            List<ExperienceMath.ExperienceSource> sourcePriority) {
        Objects.requireNonNull(sourcePriority, "sourcePriority");
        var sources = new ArrayList<ExperienceMath.ExperienceSource>();
        for (var source : sourcePriority) {
            Objects.requireNonNull(source, "sourcePriority contains null");
            if (!sources.contains(source)) {
                sources.add(source);
            }
        }
        return sources;
    }

    public long stored(MEStorage storage, ExperienceMath.ExperienceSource source) {
        ExperienceStorageAdapter adapter = defaultStorageAdapter(source);
        return adapter == null ? 0 : stored(storage, adapter);
    }

    public long stored(MEStorage storage, ExperienceStorageAdapter adapter) {
        Objects.requireNonNull(adapter, "adapter");
        if (storage == null) {
            return 0;
        }
        if (adapter.hasVariableConversion()) {
            storage = snapshotStorage(storage);
            long experience = 0;
            for (var group : adaptersByRate(storage, adapter)) {
                experience = Math.addExact(experience, stored(storage, group));
            }
            return experience;
        }
        long storageUnits = 0;
        KeyCounter availableStacks = storage.getAvailableStacks();
        for (var entry : availableStacks) {
            if (entry.getLongValue() > 0 && adapter.matches(entry.getKey())) {
                storageUnits = Math.addExact(storageUnits, entry.getLongValue());
            }
        }
        return adapter.toExperience(storageUnits);
    }

    public long extractable(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, ExperienceMath.ExperienceSource source) {
        ExperienceStorageAdapter adapter = defaultStorageAdapter(source);
        return adapter == null ? 0 : extractable(energySource, storage, actionSource, adapter);
    }

    public long extractable(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, ExperienceStorageAdapter adapter) {
        storage = snapshotStorage(storage);
        return extract(energySource, storage, actionSource, stored(storage, adapter), adapter, Actionable.SIMULATE);
    }

    public boolean canExtract(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, long amount, ExperienceMath.ExperienceSource source) {
        requireNonNegative(amount, "amount");
        ExperienceStorageAdapter adapter = defaultStorageAdapter(source);
        return amount == 0 || adapter != null && canExtract(energySource, storage, actionSource, amount, adapter);
    }

    public boolean canExtract(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, long amount, ExperienceStorageAdapter adapter) {
        requireNonNegative(amount, "amount");
        return amount == 0 || extract(energySource, storage, actionSource, amount, adapter,
                Actionable.SIMULATE) == amount;
    }

    public boolean extractExact(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, long amount, ExperienceMath.ExperienceSource source) {
        requireNonNegative(amount, "amount");
        ExperienceStorageAdapter adapter = defaultStorageAdapter(source);
        return amount == 0 || adapter != null && extractExact(energySource, storage, actionSource, amount, adapter);
    }

    public boolean extractExact(IEnergySource energySource, MEStorage storage,
            IActionSource actionSource, long amount, ExperienceStorageAdapter adapter) {
        requireNonNegative(amount, "amount");
        Objects.requireNonNull(adapter, "adapter");
        if (amount == 0) {
            return true;
        }
        storage = snapshotStorage(storage);
        if (!canExtract(energySource, storage, actionSource, amount, adapter)) {
            return false;
        }
        return extract(energySource, storage, actionSource, amount, adapter,
                Actionable.MODULATE) == amount;
    }

    public long extract(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
            long amount, ExperienceMath.ExperienceSource source, Actionable actionable) {
        requireNonNegative(amount, "amount");
        ExperienceStorageAdapter adapter = defaultStorageAdapter(source);
        return amount == 0 || adapter == null ? 0
                : extract(energySource, storage, actionSource, amount, adapter, actionable);
    }

    public long extract(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
            long amount, ExperienceStorageAdapter adapter, Actionable actionable) {
        requireNonNegative(amount, "amount");
        Objects.requireNonNull(adapter, "adapter");
        Objects.requireNonNull(actionable, "actionable");
        if (amount == 0 || storage == null) {
            return 0;
        }
        Objects.requireNonNull(energySource, "energySource");
        Objects.requireNonNull(actionSource, "actionSource");
        storage = snapshotStorage(storage);

        if (adapter.hasVariableConversion()) {
            return extractByRate(energySource, storage, actionSource, amount, adapter, actionable);
        }
        long requestedStorageUnits = adapter.toStorageUnits(amount);
        if (actionable == Actionable.MODULATE) {
            long simulatedStorageUnits = extractStorageUnits(energySource, storage, actionSource,
                    requestedStorageUnits, adapter, Actionable.SIMULATE);
            long completeExperience = adapter.toExperience(simulatedStorageUnits);
            if (completeExperience == 0) {
                return 0;
            }
            requestedStorageUnits = adapter.toStorageUnits(completeExperience);
        }
        long extractedStorageUnits = extractStorageUnits(energySource, storage, actionSource,
                requestedStorageUnits, adapter, actionable);
        return adapter.toExperience(extractedStorageUnits);
    }

    private List<ExperienceStorageAdapter> adaptersByRate(MEStorage storage, ExperienceStorageAdapter adapter) {
        var keysByRate = new LinkedHashMap<Long, Set<AEKey>>();
        for (var entry : storage.getAvailableStacks()) {
            if (entry.getLongValue() > 0 && adapter.matches(entry.getKey())) {
                long rate = adapter.storageUnitsPerExperience(entry.getKey());
                keysByRate.computeIfAbsent(rate, ignored -> new LinkedHashSet<>()).add(entry.getKey());
            }
        }
        var groups = new ArrayList<ExperienceStorageAdapter>();
        keysByRate.forEach((rate, keys) ->
                groups.add(new ExperienceStorageAdapter(adapter.source(), keys::contains, rate)));
        return groups;
    }

    private long extractByRate(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
            long amount, ExperienceStorageAdapter adapter, Actionable actionable) {
        IEnergySource extractionEnergy = actionable == Actionable.SIMULATE
                && !(energySource instanceof CumulativeSimulatingEnergySource)
                        ? new CumulativeSimulatingEnergySource(energySource) : energySource;
        long extracted = 0;
        for (var group : adaptersByRate(storage, adapter)) {
            long requested = Math.min(amount - extracted, stored(storage, group));
            if (requested == 0) {
                continue;
            }
            long groupExtracted;
            if (extractionEnergy instanceof CumulativeSimulatingEnergySource simulation) {
                double checkpoint = simulation.checkpoint();
                groupExtracted = extract(simulation, storage, actionSource, requested, group, actionable);
                simulation.restore(checkpoint);
                // Incomplete XP must not reserve energy needed by the next rate group.
                if (groupExtracted > 0) {
                    groupExtracted = extract(simulation, storage, actionSource, groupExtracted, group, actionable);
                }
            } else {
                groupExtracted = extract(extractionEnergy, storage, actionSource, requested, group, actionable);
            }
            extracted = Math.addExact(extracted, groupExtracted);
            if (extracted == amount) {
                break;
            }
        }
        return extracted;
    }

    private long extractStorageUnits(IEnergySource energySource, MEStorage storage, IActionSource actionSource,
            long requestedStorageUnits, ExperienceStorageAdapter adapter, Actionable actionable) {
        IEnergySource extractionEnergy = actionable == Actionable.SIMULATE
                && !(energySource instanceof CumulativeSimulatingEnergySource)
                        ? new CumulativeSimulatingEnergySource(energySource)
                        : energySource;
        long extracted = 0;
        KeyCounter availableStacks = storage.getAvailableStacks();
        for (var entry : availableStacks) {
            AEKey key = entry.getKey();
            if (entry.getLongValue() <= 0 || !adapter.matches(key)) {
                continue;
            }
            long remaining = requestedStorageUnits - extracted;
            if (remaining <= 0) {
                break;
            }
            long toExtract = Math.min(remaining, entry.getLongValue());
            extracted = Math.addExact(extracted, StorageHelper.poweredExtraction(extractionEnergy, storage, key,
                    toExtract, actionSource, actionable));
        }
        return extracted;
    }

    public boolean matchesSource(AEKey key, ExperienceMath.ExperienceSource source) {
        Objects.requireNonNull(key, "key");
        ExperienceStorageAdapter adapter = defaultStorageAdapter(source);
        return adapter != null && adapter.matches(key);
    }

    public boolean matchesSource(AEKey key, ExperienceStorageAdapter adapter) {
        return Objects.requireNonNull(adapter, "adapter").matches(Objects.requireNonNull(key, "key"));
    }

    public boolean isXpFluid(AEKey key) {
        if (!(key instanceof AEFluidKey fluidKey)) {
            return false;
        }
        return ExperienceFluidTags.VALUES.stream().anyMatch(fluidKey::isTagged);
    }

    private static boolean isAppliedExperiencedKey(AEKey key) {
        return key != null
                && ExperienceMath.APPLIED_EXPERIENCED_AE_KEY_ID.equals(key.getId().toString())
                && ExperienceMath.APPLIED_EXPERIENCED_AE_KEY_ID.equals(key.getType().getId().toString());
    }

    private PlayerExperienceDebit preparePlayerDebit(ServerPlayer player, long amount) {
        requireNonNegative(amount, "playerExperience");
        if (amount > Integer.MAX_VALUE) {
            return null;
        }
        long current = playerRaw(player);
        if (amount > current) {
            return null;
        }
        long target = current - amount;
        int targetLevel = ExperienceMath.levelForTotalExperience(target);
        long points = ExperienceMath.experienceIntoLevel(target);
        if (points > Integer.MAX_VALUE) {
            return null;
        }
        return new PlayerExperienceDebit((int) amount, targetLevel, (int) points);
    }

    private void applyPlayerDebit(ServerPlayer player, PlayerExperienceDebit debit) {
        if (debit.amount() == 0) {
            return;
        }
        player.setExperienceLevels(debit.targetLevel());
        player.setExperiencePoints(debit.pointsIntoLevel());
        player.totalExperience = (int) Math.max(0L, (long) player.totalExperience - debit.amount());
        player.increaseScore(-debit.amount());
    }

    private static void requireNonNegative(long value, String name) {
        if (value < 0) {
            throw new IllegalArgumentException(name + " must be non-negative");
        }
    }

    private record PlayerExperienceDebit(int amount, int targetLevel, int pointsIntoLevel) {
    }

    private static MEStorage snapshotStorage(MEStorage storage) {
        return storage == null || storage instanceof OperationStorage ? storage : new OperationStorage(storage);
    }

    /** Shares one full report within an API operation; permission and energy checks remain live. */
    private static final class OperationStorage implements MEStorage {
        private final MEStorage delegate;
        private KeyCounter availableStacks;

        private OperationStorage(MEStorage delegate) {
            this.delegate = delegate;
        }

        @Override
        public KeyCounter getAvailableStacks() {
            if (availableStacks == null) {
                availableStacks = delegate.getAvailableStacks();
            }
            return availableStacks;
        }

        @Override
        public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
            if (mode == Actionable.MODULATE) {
                availableStacks = null;
            }
            return delegate.extract(key, amount, mode, source);
        }

        @Override
        public Component getDescription() {
            return delegate.getDescription();
        }
    }

    private static final class CumulativeSimulatingEnergySource implements IEnergySource {
        private final IEnergySource delegate;
        private double reserved;

        private CumulativeSimulatingEnergySource(IEnergySource delegate) {
            this.delegate = delegate;
        }

        private double checkpoint() {
            return reserved;
        }

        private void restore(double checkpoint) {
            if (checkpoint < 0 || checkpoint > reserved) {
                throw new IllegalArgumentException("Invalid cumulative energy checkpoint");
            }
            reserved = checkpoint;
        }

        @Override
        public double extractAEPower(double amount, Actionable mode, PowerMultiplier usePowerMultiplier) {
            Objects.requireNonNull(mode, "mode");
            Objects.requireNonNull(usePowerMultiplier, "usePowerMultiplier");
            if (amount <= 0) {
                return 0;
            }
            if (mode == Actionable.MODULATE) {
                throw new IllegalStateException("CumulativeSimulatingEnergySource is simulation-only");
            }
            var energySource = Objects.requireNonNull(this.delegate, "energySource");
            double totalRequest = this.reserved + amount;
            double availableForTotal = Math.min(totalRequest,
                    energySource.extractAEPower(totalRequest, Actionable.SIMULATE, usePowerMultiplier));
            double availableAfterReserved = Math.max(0, availableForTotal - this.reserved);
            double extracted = Math.min(amount, availableAfterReserved);
            this.reserved += extracted;
            return extracted;
        }
    }

    private static final class ExperienceFluidTags {
        private static final List<TagKey<Fluid>> VALUES = List.of(
                xpFluidTag("c", "experience"),
                xpFluidTag("c", "fluid_xp"),
                xpFluidTag("c", "fluid_experience"),
                xpFluidTag("c", "experience_fluid"),
                xpFluidTag("forge", "experience"),
                xpFluidTag("forge", "fluid_xp"),
                xpFluidTag("forge", "fluid_experience"),
                xpFluidTag("forge", "experience_fluid"));
    }

    private static TagKey<Fluid> xpFluidTag(String namespace, String path) {
        return TagKey.create(Registries.FLUID, new ResourceLocation(namespace, path));
    }
}
