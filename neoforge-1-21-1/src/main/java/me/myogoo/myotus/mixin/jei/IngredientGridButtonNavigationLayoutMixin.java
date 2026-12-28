package me.myogoo.myotus.mixin.jei;

import java.util.Set;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.myogoo.myotus.client.compat.JeiGridSlots;
import mezz.jei.common.util.ImmutableRect2i;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Only accelerate candidate scoring. JEI still places the grid, navigation and actual slots. */
@Pseudo
@Mixin(targets = "mezz.jei.gui.overlay.ingredients.IngredientGridButtonNavigationLayout", remap = false)
abstract class IngredientGridButtonNavigationLayoutMixin {
    // The padding used by JEI's private isSlotBlocked is not an API contract.
    @Unique
    private static final boolean myotus$knownSlotRules = ModList.get().getModContainerById("jei")
            .map(mod -> mod.getModInfo().getVersion().toString())
            .map(Set.of("19.57.0.446", "19.64.0.455", "19.76.1.484")::contains)
            .orElse(false);

    @WrapOperation(method = "createRectangularLayout(Lmezz/jei/common/config/IIngredientGridConfig;"
            + "Lmezz/jei/common/util/ImmutableRect2i;Ljava/util/Set;)"
            + "Lmezz/jei/gui/overlay/ingredients/IngredientGridWithNavigationLayout;",
            at = @At(value = "INVOKE", target = "Lmezz/jei/gui/overlay/ingredients/IngredientGridLayout;"
                    + "calculateAvailableSlotCount(Lmezz/jei/common/util/ImmutableRect2i;Ljava/util/Set;)I"),
            require = 0)
    private static int myotus$countAvailable(ImmutableRect2i grid, Set<ImmutableRect2i> exclusions,
                                             Operation<Integer> original) {
        if (myotus$knownSlotRules) {
            int available = JeiGridSlots.count(grid, exclusions);
            if (available >= 0) return available;
        }
        return original.call(grid, exclusions);
    }
}
