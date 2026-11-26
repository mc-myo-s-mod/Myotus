package me.myogoo.myotus;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestPlan;

public final class ForgeTestBootstrapListener implements TestExecutionListener {
    @Override
    public void testPlanExecutionStarted(TestPlan testPlan) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
}
