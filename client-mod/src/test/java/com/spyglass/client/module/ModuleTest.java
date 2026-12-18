package com.spyglass.client.module;

import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.module.setting.Setting;
import org.junit.Test;
import org.lwjgl.input.Keyboard;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ModuleTest {
    @Test
    public void newModuleHasValidatedMetadataAndDisabledDefaults() {
        Keybind keybind = new Keybind(Keyboard.KEY_R);
        TestModule module = new TestModule("  Example  ", ModuleCategory.COMBAT, keybind);

        assertEquals("Example", module.getName());
        assertEquals("Test module description", module.getDescription());
        assertEquals(ModuleCategory.COMBAT, module.getCategory());
        assertSame(keybind, module.getKeybind());
        assertFalse(module.isEnabled());
        assertTrue(module.getSettings().isEmpty());
        assertNull(module.getSetting("missing"));
        assertNull(module.getSetting(null));
    }

    @Test
    public void constructorRejectsInvalidMetadata() {
        assertThrows(NullPointerException.class,
                () -> new Module(null, "description", ModuleCategory.MISC) {
                });
        assertThrows(IllegalArgumentException.class,
                () -> new Module("   ", "description", ModuleCategory.MISC) {
                });
        assertThrows(NullPointerException.class,
                () -> new Module("Example", null, ModuleCategory.MISC) {
                });
        assertThrows(NullPointerException.class,
                () -> new Module("Example", "description", null) {
                });
        assertThrows(NullPointerException.class,
                () -> new Module("Example", "description", ModuleCategory.MISC, null) {
                });
    }

    @Test
    public void lifecycleHooksRunOnlyOnActualTransitionsAndSeeNewState() {
        TestModule module = new TestModule("Lifecycle", ModuleCategory.MISC);

        module.setEnabled(false);
        assertTrue(module.events.isEmpty());

        module.setEnabled(true);
        module.setEnabled(true);
        assertTrue(module.isEnabled());
        assertEquals(Collections.singletonList("enable:true"), module.events);

        module.toggle();
        module.setEnabled(false);
        assertFalse(module.isEnabled());
        assertEquals(2, module.events.size());
        assertEquals("disable:false", module.events.get(1));

        module.toggle();
        assertTrue(module.isEnabled());
        assertEquals(3, module.events.size());
        assertEquals("enable:true", module.events.get(2));
    }

    @Test
    public void failedEnableRollsBackStateAndCanBeRetried() {
        TestModule module = new TestModule("Failure", ModuleCategory.MISC);
        module.failOnEnable = true;

        assertThrows(IllegalStateException.class, () -> module.setEnabled(true));
        assertFalse(module.isEnabled());
        assertEquals(Collections.singletonList("enable:true"), module.events);

        module.failOnEnable = false;
        module.setEnabled(true);
        assertTrue(module.isEnabled());
    }

    @Test
    public void failedDisableRollsBackState() {
        TestModule module = new TestModule("Failure", ModuleCategory.MISC);
        module.setEnabled(true);
        module.failOnDisable = true;

        assertThrows(IllegalStateException.class, () -> module.setEnabled(false));
        assertTrue(module.isEnabled());
        assertEquals("disable:false", module.events.get(module.events.size() - 1));
    }

    @Test
    public void settingsAreOwnedByTheModuleInDeclarationOrder() {
        ConfiguredModule module = new ConfiguredModule();

        assertEquals(2, module.getSettings().size());
        assertSame(module.flag, module.getSettings().get(0));
        assertSame(module.amount, module.getSettings().get(1));
        assertSame(module.flag, module.getSetting(" FLAG "));
        assertEquals(Boolean.TRUE, module.flag.getValue());
        assertEquals(Double.valueOf(2.0D), module.amount.getValue());
        assertThrows(UnsupportedOperationException.class,
                () -> module.getSettings().add(new BooleanSetting("Extra", false)));
    }

    @Test
    public void duplicateSettingNamesWithinAModuleAreRejected() {
        assertThrows(IllegalArgumentException.class, DuplicateSettingModule::new);
    }

    @Test
    public void keybindCanBeReplacedButNotCleared() {
        TestModule module = new TestModule("Keys", ModuleCategory.MISC, new Keybind(Keyboard.KEY_R));
        Keybind replacement = new Keybind(Keyboard.KEY_G);

        module.setKeybind(replacement);

        assertSame(replacement, module.getKeybind());
        assertThrows(NullPointerException.class, () -> module.setKeybind(null));
    }

    private static final class ConfiguredModule extends Module {
        private final BooleanSetting flag = addSetting(new BooleanSetting("Flag", "A flag", true));
        private final NumberSetting amount = addSetting(new NumberSetting("Amount", "An amount", 2.0D, 0.0D, 10.0D, 1.0D));

        private ConfiguredModule() {
            super("Configured", "Owns settings", ModuleCategory.MISC);
        }
    }

    private static final class DuplicateSettingModule extends Module {
        private DuplicateSettingModule() {
            super("Duplicate", "Has duplicate settings", ModuleCategory.MISC);
            addSetting(new BooleanSetting("Same", true));
            addSetting(new NumberSetting(" same ", 1.0D, 0.0D, 2.0D, 1.0D));
        }
    }
}
