package me.myogoo.myotus.mixin.rei;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.shedaniel.rei.api.client.gui.widgets.TextField;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** AE2 15.4.12 calls the named REI method even on Forge, where it is reobfuscated. */
@Pseudo
@Mixin(targets = "appeng.integration.modules.rei.ReiItemListModAdapter", remap = false)
public abstract class ReiItemListModAdapterMixin {
    @WrapOperation(method = "hasSearchFocus()Z", require = 0, at = @At(value = "INVOKE",
            target = "Lme/shedaniel/rei/api/client/gui/widgets/TextField;isFocused()Z"))
    private boolean myotus$mappedSearchFocus(TextField field, Operation<Boolean> original) {
        // Calling through Minecraft's interface lets Forge map the method in both dev and production.
        return field instanceof GuiEventListener listener ? listener.isFocused() : original.call(field);
    }
}
