package me.myogoo.myotus.config;

import me.myogoo.myotus.api.client.TerminalWidthMode;
import me.myogoo.myotus.client.TerminalModulePositions;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public class MyotusClientConfig {
    public static Client CLIENT = new Client();
    public static class Client {
        private final ForgeConfigSpec spec;
        private final Set<ForgeConfigSpec.ConfigValue<List<Integer>>> additionalPanelPositions = new LinkedHashSet<>();
        public final ForgeConfigSpec.BooleanValue openSidePanel;
        public final ForgeConfigSpec.BooleanValue showUpgradePanelButton;
        public final ForgeConfigSpec.BooleanValue showViewCellSlots;
        public final ForgeConfigSpec.BooleanValue animatePanelMovement;
        public final ForgeConfigSpec.BooleanValue snapPanelMovement;
        public final ForgeConfigSpec.BooleanValue highlightPanelHandle;
        public final ForgeConfigSpec.EnumValue<TerminalWidthMode> terminalWidthMode;

        Client() {
            var builder = new ForgeConfigSpec.Builder();
            builder.push("tab");
            this.openSidePanel = builder
                    .comment("Whether to open the upgrade terminal panel when the terminal is opened.")
                    .define("openSidePanel", false);
            this.showUpgradePanelButton = builder
                    .comment("Whether to show the upgrade panel toggle button in the terminal left toolbar.")
                    .define("showUpgradePanelButton", true);
            this.showViewCellSlots = builder
                    .comment("Legacy setting, ignored on 1.20.1. AE2 manages its own View Cell slots.")
                    .define("showViewCellSlots", true);
            builder.pop();

            builder.push("terminalModules");
            animatePanelMovement = builder
                    .comment("Whether to animate large terminal panel relocations.")
                    .define("animatePanelMovement", true);
            snapPanelMovement = builder
                    .comment("Snap dragged module panels to nearby terminal and module edges.")
                    .define("snapPanelMovement", true);
            highlightPanelHandle = builder
                    .comment("Highlight the drag handle and show the drop preview and blocked-position outline.")
                    .define("highlightPanelHandle", true);
            builder.pop();

            builder.push("terminal");
            terminalWidthMode = builder
                    .comment("COMPACT uses the native terminal style. WIDE uses its dedicated wide style when available.")
                    .defineEnum("widthMode", TerminalWidthMode.COMPACT);
            builder.pop();

            this.spec = builder.build();
        }

        public ForgeConfigSpec get() {
            return spec;
        }

        public void save() {
            spec.save();
        }

        public void registerTerminalModulePosition(ForgeConfigSpec.ConfigValue<List<Integer>> savedPosition) {
            additionalPanelPositions.add(Objects.requireNonNull(savedPosition, "savedPosition"));
        }

        public void resetPanelPositions() {
            for (var position : additionalPanelPositions) {
                position.set(List.of());
            }
            for (var position : additionalPanelPositions) {
                position.save();
            }
            TerminalModulePositions.resetAll();
        }
    }
}
