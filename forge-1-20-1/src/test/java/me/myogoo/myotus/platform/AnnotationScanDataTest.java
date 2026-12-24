package me.myogoo.myotus.platform;

import me.myogoo.myotus.api.annotation.MyoSortBlacklist;
import me.myogoo.ssec.api.command.SSCommand;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.language.ModFileScanData;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

import java.lang.annotation.ElementType;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnnotationScanDataTest {
    @Test
    void onlyOwnAndDependentFilesContributeCommands() {
        var standalone = mod("other_host");
        var addon = mod("addon");
        var dependency = mock(IModInfo.ModVersion.class);
        when(dependency.getModId()).thenReturn("myotus");
        doReturn(List.of(dependency)).when(addon).getDependencies();

        assertEquals(1, commandsIn(mod("myotus")));
        assertEquals(1, commandsIn(addon));
        assertEquals(1, commandsIn(standalone, addon));
        assertEquals(0, commandsIn(standalone));
        assertEquals(0, commandsIn());
    }

    private static IModInfo mod(String id) {
        var mod = mock(IModInfo.class);
        when(mod.getModId()).thenReturn(id);
        return mod;
    }

    private static long commandsIn(IModInfo... mods) {
        var file = mock(IModFileInfo.class);
        doReturn(List.of(mods)).when(file).getMods();
        var scan = mock(ModFileScanData.class);
        when(scan.getIModInfoData()).thenReturn(List.of(file));
        var target = Type.getObjectType("test/OnlyMetadata");
        when(scan.getAnnotations()).thenReturn(Set.of(
                new ModFileScanData.AnnotationData(Type.getType(SSCommand.class), ElementType.TYPE, target, "", Map.of()),
                new ModFileScanData.AnnotationData(Type.getType(MyoSortBlacklist.class), ElementType.TYPE, target, "", Map.of())));

        var annotations = AnnotationScanData.annotationsIn(scan).toList();
        assertEquals(1, annotations.stream().filter(a -> a.annotationType().equals(Type.getType(MyoSortBlacklist.class))).count());
        return annotations.stream().filter(a -> a.annotationType().equals(Type.getType(SSCommand.class))).count();
    }
}
