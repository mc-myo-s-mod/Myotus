package me.myogoo.myotus.menu;

/** Forge NBT stores an unsigned byte slot; the component codec also accepts indices 0 through 255. */
final class ModuleContainerSize {
    private ModuleContainerSize() {}

    static void validate(int size) {
        if (size < 1 || size > 256) {
            throw new IllegalArgumentException("Terminal module container size must be 1..256, got " + size);
        }
    }
}
