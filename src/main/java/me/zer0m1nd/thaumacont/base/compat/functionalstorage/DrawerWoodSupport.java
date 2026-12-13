package me.zer0m1nd.thaumacont.base.compat.functionalstorage;

import org.apache.maven.artifact.versioning.DefaultArtifactVersion;

/** Functional Storage's Forge version sometimes includes the Minecraft version as a prefix. */
public final class DrawerWoodSupport {
    private DrawerWoodSupport() {}
    public static boolean supports(String version) {
        String prefix = "1.20.1-";
        var api = new DefaultArtifactVersion(version.startsWith(prefix) ? version.substring(prefix.length()) : version);
        return api.compareTo(new DefaultArtifactVersion("1.2.13")) >= 0 && api.compareTo(new DefaultArtifactVersion("1.3")) < 0;
    }
}
