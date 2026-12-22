package me.myogoo.myotus.api.experience;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/** Shared validation and conversion rules, independent of the loader's storage key type. */
final class ExperienceStorageConversion<K> {
    private final ExperienceMath.ExperienceSource source;
    private final Predicate<K> matcher;
    private final long fixedRate;
    private final ToLongFunction<K> rateByKey;

    ExperienceStorageConversion(ExperienceMath.ExperienceSource source, Predicate<K> matcher, long fixedRate) {
        this.source = requireStorageSource(source);
        this.matcher = Objects.requireNonNull(matcher, "matcher");
        this.fixedRate = requirePositiveRate(fixedRate);
        this.rateByKey = null;
    }

    ExperienceStorageConversion(ExperienceMath.ExperienceSource source, Predicate<K> matcher, ToLongFunction<K> rateByKey) {
        this.source = requireStorageSource(source);
        this.matcher = Objects.requireNonNull(matcher, "matcher");
        this.rateByKey = Objects.requireNonNull(rateByKey, "rateByKey");
        this.fixedRate = 0;
    }

    ExperienceMath.ExperienceSource source() {
        return source;
    }

    boolean matches(K key) {
        return key != null && matcher.test(key);
    }

    boolean hasVariableConversion() {
        return rateByKey != null;
    }

    long storageUnitsPerExperience() {
        if (hasVariableConversion()) {
            throw new IllegalStateException("A storage key is required for a per-key conversion");
        }
        return fixedRate;
    }

    long storageUnitsPerExperience(K key) {
        Objects.requireNonNull(key, "key");
        return rateByKey == null ? fixedRate : requirePositiveRate(rateByKey.applyAsLong(key));
    }

    long toExperience(long storageUnits) {
        requireNonNegative(storageUnits, "storageUnits");
        return storageUnits / storageUnitsPerExperience();
    }

    long toStorageUnits(long experience) {
        requireNonNegative(experience, "experience");
        return Math.multiplyExact(experience, storageUnitsPerExperience());
    }

    private static ExperienceMath.ExperienceSource requireStorageSource(ExperienceMath.ExperienceSource source) {
        Objects.requireNonNull(source, "source");
        if (source == ExperienceMath.ExperienceSource.PLAYER) {
            throw new IllegalArgumentException("PLAYER is not an AE storage source");
        }
        return source;
    }

    private static long requirePositiveRate(long rate) {
        if (rate <= 0) {
            throw new IllegalArgumentException("storageUnitsPerExperience must be positive");
        }
        return rate;
    }

    private static void requireNonNegative(long value, String name) {
        if (value < 0) {
            throw new IllegalArgumentException(name + " must be non-negative");
        }
    }
}
