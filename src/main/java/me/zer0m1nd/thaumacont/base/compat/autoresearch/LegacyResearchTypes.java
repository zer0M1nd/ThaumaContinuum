package me.zer0m1nd.thaumacont.base.compat.autoresearch;

import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;

/** Relink the original AutoResearch binaries when Forge defines them. Their JAR stays untouched. */
public final class LegacyResearchTypes {
    private static final String OLD_ROOT = "tc4revival/";
    private static final String ROOT = "me/zer0m1nd/thaumacont/base/";
    private static final Remapper TYPES = new Remapper() {
        @Override
        public String map(String name) {
            return name.startsWith(OLD_ROOT) ? ROOT + name.substring(OLD_ROOT.length()) : name;
        }

        @Override
        public Object mapValue(Object value) {
            // The book overlay looks up two screen/navigation classes by their binary names.
            if (value instanceof String name && name.startsWith("tc4revival.")) {
                return map(name.replace('.', '/')).replace('/', '.');
            }
            return super.mapValue(value);
        }
    };

    private LegacyResearchTypes() {}

    public static void relink(ClassNode target) {
        ClassNode updated = new ClassNode();
        target.accept(new ClassRemapper(updated, TYPES));
        target.superName = updated.superName;
        target.interfaces = updated.interfaces;
        target.signature = updated.signature;
        target.outerClass = updated.outerClass;
        target.outerMethodDesc = updated.outerMethodDesc;
        target.innerClasses = updated.innerClasses;
        target.visibleAnnotations = updated.visibleAnnotations;
        target.invisibleAnnotations = updated.invisibleAnnotations;
        target.visibleTypeAnnotations = updated.visibleTypeAnnotations;
        target.invisibleTypeAnnotations = updated.invisibleTypeAnnotations;
        target.recordComponents = updated.recordComponents;
        target.fields = updated.fields;
        target.methods = updated.methods;
    }
}
