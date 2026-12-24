package me.myogoo.myotus.platform;

import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.util.reflect.annotation.AnnotationScanner.ScannedAnnotation;
import me.myogoo.ssec.api.command.SSCommand;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.ModFileScanData;
import net.minecraftforge.forgespi.language.ModFileScanData.AnnotationData;
import org.objectweb.asm.Type;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

public final class AnnotationScanData {
    private static final Type SSEC_COMMAND = Type.getType(SSCommand.class);

    private AnnotationScanData() {
    }

    public static Stream<ScannedAnnotation> getAnnotations() {
        return ModList.get().getAllScanData().stream().flatMap(AnnotationScanData::annotationsIn);
    }

    static Stream<ScannedAnnotation> annotationsIn(ModFileScanData file) {
        // Other SSEC hosts own their command trees. Unrelated integration markers still apply globally.
        boolean ownsCommands = file.getIModInfoData().stream()
                .flatMap(info -> info.getMods().stream())
                .anyMatch(mod -> Myotus.MODID.equals(mod.getModId()) || mod.getDependencies().stream()
                        .anyMatch(dependency -> Myotus.MODID.equals(dependency.getModId())));
        return file.getAnnotations().stream()
                .filter(annotation -> ownsCommands || !SSEC_COMMAND.equals(annotation.annotationType()))
                .map(AnnotationScanData::wrap);
    }

    public static Map<String, String> getClassHierarchy() {
        Map<String, String> parents = new LinkedHashMap<>();
        ModList.get().getAllScanData().forEach(scanData -> scanData.getClasses().forEach(clazz -> {
            if (clazz.parent() != null) {
                parents.putIfAbsent(clazz.clazz().getClassName(), clazz.parent().getClassName());
            }
        }));
        return parents;
    }

    private static ScannedAnnotation wrap(AnnotationData annotation) {
        return new ScannedAnnotation(annotation.annotationType(), annotation.targetType(), annotation.clazz());
    }
}
