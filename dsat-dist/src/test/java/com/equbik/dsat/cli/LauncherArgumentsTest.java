package com.equbik.dsat.cli;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LauncherArgumentsTest {

    @Test
    void withoutTheOptionThereIsNoPluginDirectory() {
        Launcher.Arguments arguments = Launcher.Arguments.parse(new String[]{"env.json", "a.json", "b.json"});

        assertNull(arguments.pluginDir());
        assertEquals(List.of("env.json", "a.json", "b.json"), arguments.positional());
    }

    @Test
    void theOptionCanComeFirstLastOrWithAnEqualsSign() {
        assertEquals(Path.of("p"), Launcher.Arguments.parse(new String[]{"--plugins", "p", "e", "s"}).pluginDir());
        assertEquals(Path.of("p"), Launcher.Arguments.parse(new String[]{"e", "s", "--plugins", "p"}).pluginDir());
        assertEquals(Path.of("p"), Launcher.Arguments.parse(new String[]{"e", "--plugins=p", "s"}).pluginDir());
        assertEquals(List.of("e", "s"), Launcher.Arguments.parse(new String[]{"e", "--plugins=p", "s"}).positional());
    }

    @Test
    void usageErrors() {
        assertNull(Launcher.Arguments.parse(new String[]{"e"}));
        assertNull(Launcher.Arguments.parse(new String[]{"e", "s", "--plugins"}));
        assertNull(Launcher.Arguments.parse(new String[]{"--plugins", "p", "e"}));
        assertNull(Launcher.Arguments.parse(new String[]{"--plugins", "p", "--plugins", "q", "e", "s"}));
    }

    @Test
    void thereIsNoDefaultFolderWhenNotRunFromAJar() {
        assertTrue(Launcher.defaultPluginDir().isEmpty());
    }

    @Test
    void theVersionIsUnknownWhenNotRunFromAJar() {
        assertEquals("unknown", Launcher.version());
        assertTrue(Launcher.USAGE.contains(Launcher.VERSION_OPTION));
    }

}
