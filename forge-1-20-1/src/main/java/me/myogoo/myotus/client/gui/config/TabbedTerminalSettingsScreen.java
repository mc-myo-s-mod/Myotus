package me.myogoo.myotus.client.gui.config;

import net.minecraft.network.chat.Component;
import appeng.client.gui.Icon;
import appeng.client.gui.me.common.MEStorageScreen;
import appeng.client.gui.me.common.TerminalSettingsScreen;
import appeng.menu.me.common.MEStorageMenu;
import appeng.client.gui.widgets.TabButton;

import me.myogoo.myotus.api.config.MyoConfigTab;
import me.myogoo.myotus.impl.ConfigManager;
import me.myogoo.myotus.client.TranslateKey;
import me.myogoo.myotus.client.gui.widgets.button.CustomTabButton;
import me.myogoo.myotus.client.gui.widgets.button.MyoReportButton;
import net.minecraft.client.renderer.Rect2i;

import java.util.ArrayList;
import java.util.List;

public class TabbedTerminalSettingsScreen<C extends MEStorageMenu> extends TerminalSettingsScreen<C> {

    private final List<TabButton> tabButtons = new ArrayList<>();
    private final MEStorageScreen<C> parentScreen;
    private final List<MyoConfigTab> customTabs;

    public TabbedTerminalSettingsScreen(MEStorageScreen<C> parent) {
        super(parent);
        this.parentScreen = parent;
        this.customTabs = new ArrayList<>(ConfigManager.INSTANCE.getVisibleTabs(this.menu));
        this.addToLeftToolbar(new MyoReportButton());
    }

    @Override
    protected void init() {
        super.init();

        tabButtons.clear();
        buildTabBar();
    }

    private void buildTabBar() {
        TabButton ae2Tab = new TabButton(Icon.WRENCH, Component.translatable(TranslateKey.GUI.TITLE_AE2_TERMINAL_SETTING.key()),
                btn -> {
                });
        ae2Tab.setStyle(TabButton.Style.HORIZONTAL);
        ae2Tab.setSelected(true);
        this.addRenderableWidget(ae2Tab);
        tabButtons.add(ae2Tab);

        for (var tab : customTabs) {
            CustomTabButton tabBtn = tab.getTabButton(button -> selectTab(tab));
            tabBtn.setStyle(TabButton.Style.HORIZONTAL);
            tabBtn.setSelected(false);
            this.addRenderableWidget(tabBtn);
            tabButtons.add(tabBtn);
        }

        positionTabs();
    }

    private void positionTabs() {
        int startX = this.leftPos + this.imageWidth - 3;
        int currentY = this.topPos + 2;
        for (int i = 0; i < tabButtons.size(); i++) {
            TabButton tab = tabButtons.get(i);
            tab.setPosition(startX, currentY);
            currentY += tab.getHeight();
        }
    }

    @Override
    public List<Rect2i> getExclusionZones() {
        var list = super.getExclusionZones();
        int startX = this.leftPos + this.imageWidth - 3;
        int startY = this.topPos + 2;
        list.add(new Rect2i(startX, startY, 22, 22 * tabButtons.size()));
        return list;
    }

    private void selectTab(MyoConfigTab tab) {
        // This is another view of the same menu. AE2 preserves its slots and skips menu removal.
        switchToScreen(new CustomConfigTabScreen<>(this.parentScreen, tab));
    }

}
