package me.myogoo.myotus.api.experience;

import appeng.api.stacks.AEKey;

import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * Converts one AE storage key family between storage units and normalized raw experience points.
 *
 * <p>AE fluid amounts are storage units (mB), not experience points. Explicit adapters supply their
 * conversion; Myotus' configured fluid adapter snapshots server defaults and fluid-ID exceptions.</p>
 */
public final class ExperienceStorageAdapter {
    private final ExperienceStorageConversion<AEKey> conversion;

    /**
     * Creates an adapter for one network-backed experience source.
     *
     * @param source source represented by matching keys; {@code PLAYER} is not network-backed
     * @param matcher deterministic predicate selecting compatible AE keys; matchers passed together in one
     *                API operation must not overlap
     * @param storageUnitsPerExperience exact number of storage units representing one raw XP point
     */
    public ExperienceStorageAdapter(ExperienceMath.ExperienceSource source, Predicate<AEKey> matcher,
            long storageUnitsPerExperience) {
        conversion = new ExperienceStorageConversion<>(source, matcher, storageUnitsPerExperience);
    }

    /** Creates a per-key conversion; the matcher and positive rates must remain stable during an operation. */
    public ExperienceStorageAdapter(ExperienceMath.ExperienceSource source, Predicate<AEKey> matcher,
            ToLongFunction<AEKey> rateByKey) {
        conversion = new ExperienceStorageConversion<>(source, matcher, rateByKey);
    }

    public ExperienceMath.ExperienceSource source() {
        return conversion.source();
    }

    public long storageUnitsPerExperience() {
        return conversion.storageUnitsPerExperience();
    }

    public boolean hasVariableConversion() {
        return conversion.hasVariableConversion();
    }

    public long storageUnitsPerExperience(AEKey key) {
        return conversion.storageUnitsPerExperience(key);
    }

    public boolean matches(AEKey key) {
        return conversion.matches(key);
    }

    /** Converts complete storage-unit groups to raw XP, leaving partial groups unavailable. */
    public long toExperience(long storageUnits) {
        return conversion.toExperience(storageUnits);
    }

    /** Converts raw XP to the exact storage units that must be extracted. */
    public long toStorageUnits(long experience) {
        return conversion.toStorageUnits(experience);
    }
}
