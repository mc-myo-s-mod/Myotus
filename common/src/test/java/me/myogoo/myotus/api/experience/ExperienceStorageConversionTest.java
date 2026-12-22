package me.myogoo.myotus.api.experience;

import org.junit.jupiter.api.Test;

import static me.myogoo.myotus.api.experience.ExperienceMath.ExperienceSource.FLUID_XP;
import static me.myogoo.myotus.api.experience.ExperienceMath.ExperienceSource.PLAYER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExperienceStorageConversionTest {
    @Test
    void fixedRateKeepsPartialUnitsInStorageAndRejectsOverflow() {
        var conversion = new ExperienceStorageConversion<String>(FLUID_XP, "xp"::equals, 20);
        assertEquals(FLUID_XP, conversion.source());
        assertFalse(conversion.hasVariableConversion());
        assertTrue(conversion.matches("xp"));
        assertFalse(conversion.matches("water"));
        assertEquals(20, conversion.storageUnitsPerExperience("xp"));
        assertThrows(NullPointerException.class, () -> conversion.storageUnitsPerExperience(null));
        assertEquals(2, conversion.toExperience(59));
        assertEquals(40, conversion.toStorageUnits(2));
        assertThrows(ArithmeticException.class, () -> conversion.toStorageUnits(Long.MAX_VALUE));
    }

    @Test
    void variableRateRequiresAKeyAndNeverRunsTheMatcherImplicitly() {
        var conversion = new ExperienceStorageConversion<String>(FLUID_XP, key -> {
            throw new AssertionError("Unexpected matcher invocation");
        }, key -> key.equals("xp") ? 1L : 0L);

        assertTrue(conversion.hasVariableConversion());
        assertFalse(conversion.matches(null));
        assertEquals(1, conversion.storageUnitsPerExperience("xp"));
        assertThrows(IllegalArgumentException.class, () -> conversion.storageUnitsPerExperience("invalid"));
        assertThrows(IllegalStateException.class, () -> conversion.toExperience(20));
        assertThrows(IllegalStateException.class, () -> conversion.toStorageUnits(1));
        assertThrows(IllegalArgumentException.class, () -> conversion.toExperience(-1));
        assertThrows(IllegalArgumentException.class, () -> conversion.toStorageUnits(-1));
    }

    @Test
    void validatesSourceThenMatcherThenRate() {
        assertThrows(IllegalArgumentException.class, () -> new ExperienceStorageConversion<>(PLAYER, null, 0));
        assertEquals("matcher", assertThrows(NullPointerException.class,
                () -> new ExperienceStorageConversion<>(FLUID_XP, null, 0)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> new ExperienceStorageConversion<>(FLUID_XP, key -> true, 0));
        assertEquals("rateByKey", assertThrows(NullPointerException.class,
                () -> new ExperienceStorageConversion<>(FLUID_XP, key -> true, null)).getMessage());
    }
}
