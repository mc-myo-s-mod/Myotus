package me.myogoo.myotus.client.gui.config;

import net.minecraft.network.chat.Component;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.widgets.AECheckbox;
import me.myogoo.myotus.api.config.MyoConfigTabScreen;
import me.myogoo.myotus.client.TranslateKey;

import appeng.client.gui.WidgetContainer;
import me.myogoo.myotus.client.gui.widgets.KeyBindingButton;
import me.myogoo.myotus.config.MyotusClientConfig;

public class MyotusConfigScreen implements MyoConfigTabScreen {
    private AECheckbox showUpgradePanelButtonCheckbox;
    private AECheckbox animatePanelMovementCheckbox;
    private AECheckbox snapPanelMovementCheckbox;
    private AECheckbox highlightPanelHandleCheckbox;

    @Override
    public void buildTab(WidgetContainer widgets, AEBaseScreen<?> screen) {
        showUpgradePanelButtonCheckbox = widgets.addCheckbox("show_upgrade_panel_button",
                Component.translatable(TranslateKey.GUI.SHOW_UPGRADE_PANEL_BUTTON.key()), this::save);
        var viewCells = widgets.addCheckbox("show_view_cell_button",
                Component.translatable(TranslateKey.GUI.SHOW_VIEW_CELL_SLOT.key()).append(" ")
                        .append(Component.translatable(TranslateKey.GUI.SHOW_VIEW_CELL_SLOT_ONLY.key())), () -> {});
        viewCells.active = false;
        widgets.add("key:open_terminal_setting", new KeyBindingButton(
                Component.translatable(TranslateKey.KEY.OPEN_TERMINAL_SETTING.key()), keys -> {
        }));

        widgets.add("key:toggle_upgrade_terminal_panel", new KeyBindingButton(
                Component.translatable(TranslateKey.KEY.TOGGLE_UPGRADE_TERMINAL_PANEL.key()), keys -> {
        }));
        widgets.addButton("reset_positions", Component.translatable("gui.myotus.terminal_module.reset_positions"),
                MyotusClientConfig.CLIENT::resetPanelPositions);
        animatePanelMovementCheckbox = widgets.addCheckbox("animate_panel_movement",
                Component.translatable("gui.myotus.terminal_module.animate_movement"), this::save);
        snapPanelMovementCheckbox = widgets.addCheckbox("snap_panel_movement",
                Component.translatable("gui.myotus.terminal_module.snap_movement"), this::save);
        highlightPanelHandleCheckbox = widgets.addCheckbox("highlight_panel_handle",
                Component.translatable("gui.myotus.terminal_module.highlight_handle"), this::save);
        updateState();
    }

    protected void updateState() {
        if (showUpgradePanelButtonCheckbox != null) {
            showUpgradePanelButtonCheckbox.setSelected(MyotusClientConfig.CLIENT.showUpgradePanelButton.get());
        }
        if (animatePanelMovementCheckbox != null) {
            animatePanelMovementCheckbox.setSelected(MyotusClientConfig.CLIENT.animatePanelMovement.get());
        }
        if (snapPanelMovementCheckbox != null) {
            snapPanelMovementCheckbox.setSelected(MyotusClientConfig.CLIENT.snapPanelMovement.get());
        }
        if (highlightPanelHandleCheckbox != null) {
            highlightPanelHandleCheckbox.setSelected(MyotusClientConfig.CLIENT.highlightPanelHandle.get());
        }
    }

    protected void save() {
        if (showUpgradePanelButtonCheckbox != null) {
            MyotusClientConfig.CLIENT.showUpgradePanelButton.set(showUpgradePanelButtonCheckbox.isSelected());
        }
        if (animatePanelMovementCheckbox != null) {
            MyotusClientConfig.CLIENT.animatePanelMovement.set(animatePanelMovementCheckbox.isSelected());
        }
        if (snapPanelMovementCheckbox != null) {
            MyotusClientConfig.CLIENT.snapPanelMovement.set(snapPanelMovementCheckbox.isSelected());
        }
        if (highlightPanelHandleCheckbox != null) {
            MyotusClientConfig.CLIENT.highlightPanelHandle.set(highlightPanelHandleCheckbox.isSelected());
        }
        MyotusClientConfig.CLIENT.get().save();
        updateState();
    }

}
