package com.spyglass.client.module;

import org.junit.Before;
import org.junit.Test;
import org.lwjgl.input.Keyboard;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ModuleManagerTest {
    private ModuleManager manager;
    private TestModule alpha;
    private TestModule beta;
    private TestModule gamma;

    @Before
    public void setUp() {
        manager = new ModuleManager();
        alpha = new TestModule("Alpha", ModuleCategory.COMBAT, new Keybind(Keyboard.KEY_R));
        beta = new TestModule("Beta", ModuleCategory.MOVEMENT, new Keybind(Keyboard.KEY_G));
        gamma = new TestModule("Gamma", ModuleCategory.COMBAT);
    }

    @Test
    public void registersModulesAndLooksThemUpByNameIgnoringCase() {
        manager.register(alpha);
        manager.register(beta);

        assertEquals(2, manager.getModuleCount());
        assertEquals(Arrays.asList(alpha, beta), manager.getModules());
        assertSame(alpha, manager.getModuleByName("Alpha"));
        assertSame(alpha, manager.getModuleByName("  aLpHa  "));
        assertSame(beta, manager.getModuleByName("BETA"));
        assertNull(manager.getModuleByName("Gamma"));
        assertNull(manager.getModuleByName(null));
        assertNull(manager.getModuleByName("   "));
        assertThrows(UnsupportedOperationException.class, () -> manager.getModules().clear());
    }

    @Test
    public void registerAllIsEquivalentToIndividualRegistrations() {
        manager.registerAll(alpha, beta, gamma);

        assertEquals(3, manager.getModuleCount());
        assertEquals(Arrays.asList(alpha, beta, gamma), manager.getModules());
    }

    @Test
    public void duplicateNamesAreRejectedAndExistingRegistrationIsPreserved() {
        manager.register(alpha);
        TestModule duplicate = new TestModule(" alpha ", ModuleCategory.MISC);

        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class, () -> manager.register(duplicate));

        assertTrue(error.getMessage().contains("Alpha"));
        assertEquals(1, manager.getModuleCount());
        assertSame(alpha, manager.getModuleByName("ALPHA"));
        assertThrows(NullPointerException.class, () -> manager.register(null));
    }

    @Test
    public void unregisterDisablesActiveModuleAndRemovesIt() {
        manager.register(alpha);
        alpha.setEnabled(true);

        assertTrue(manager.unregister(alpha));
        assertFalse(alpha.isEnabled());
        assertTrue(alpha.events.contains("disable:false"));
        assertEquals(0, manager.getModuleCount());
        assertNull(manager.getModuleByName("Alpha"));
        assertFalse(manager.unregister(alpha));
        assertFalse(manager.unregister(beta));
        assertFalse(manager.unregister(null));
        assertTrue(manager.getEnabledModules().isEmpty());
    }

    @Test
    public void categoryAndEnabledListsAreFilteredInRegistrationOrder() {
        manager.registerAll(beta, alpha, gamma);
        alpha.setEnabled(true);

        assertEquals(Collections.singletonList(beta), manager.getModules(ModuleCategory.MOVEMENT));
        assertEquals(Arrays.asList(alpha, gamma), manager.getModules(ModuleCategory.COMBAT));
        assertTrue(manager.getModules(ModuleCategory.PLAYER).isEmpty());
        assertEquals(Collections.singletonList(alpha), manager.getEnabledModules());
        assertThrows(NullPointerException.class, () -> manager.getModules(null));

        List<Module> enabledSnapshot = manager.getEnabledModules();
        List<Module> combatSnapshot = manager.getModules(ModuleCategory.COMBAT);
        beta.setEnabled(true);
        gamma.setEnabled(true);

        assertEquals(Collections.singletonList(alpha), enabledSnapshot);
        assertEquals(Arrays.asList(alpha, gamma), combatSnapshot);
        // Enabled modules follow registration order, not the order they were enabled.
        assertEquals(Arrays.asList(beta, alpha, gamma), manager.getEnabledModules());
        assertThrows(UnsupportedOperationException.class, () -> manager.getEnabledModules().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> manager.getModules(ModuleCategory.COMBAT).clear());
    }

    @Test
    public void pressingAKeyTogglesOnlyModulesBoundToThatKey() {
        manager.registerAll(alpha, beta, gamma);

        manager.onKeyPressed(Keyboard.KEY_R);
        assertTrue(alpha.isEnabled());
        assertFalse(beta.isEnabled());
        assertFalse(gamma.isEnabled());

        manager.onKeyPressed(Keyboard.KEY_F);
        assertTrue(alpha.isEnabled());
        assertFalse(beta.isEnabled());
        assertFalse(gamma.isEnabled());

        manager.onKeyPressed(Keyboard.KEY_R);
        assertFalse(alpha.isEnabled());
        assertEquals(Arrays.asList("enable:true", "disable:false"), alpha.events);

        manager.onKeyPressed(Keyboard.KEY_G);
        assertTrue(beta.isEnabled());
        assertFalse(alpha.isEnabled());
        assertFalse(gamma.isEnabled());
    }

    @Test
    public void unboundShortcutNeverTogglesAndRebindingTakesEffectImmediately() {
        manager.registerAll(alpha, gamma);

        manager.onKeyPressed(Keybind.UNBOUND);
        manager.onKeyPressed(-1);
        manager.onKeyPressed(Keyboard.KEY_R);
        assertFalse(gamma.isEnabled());
        assertTrue(alpha.isEnabled());

        alpha.getKeybind().setKeyCode(Keyboard.KEY_F);
        manager.onKeyPressed(Keyboard.KEY_R);
        manager.onKeyPressed(Keyboard.KEY_F);

        assertFalse(alpha.isEnabled());
        assertEquals(Arrays.asList("enable:true", "disable:false"), alpha.events);
    }

    @Test
    public void everyModuleSharingAHotkeyIsToggled() {
        alpha.getKeybind().setKeyCode(Keyboard.KEY_F);
        beta.getKeybind().setKeyCode(Keyboard.KEY_F);
        manager.registerAll(alpha, beta);

        manager.onKeyPressed(Keyboard.KEY_F);
        assertTrue(alpha.isEnabled());
        assertTrue(beta.isEnabled());

        manager.onKeyPressed(Keyboard.KEY_F);
        assertFalse(alpha.isEnabled());
        assertFalse(beta.isEnabled());
    }

    @Test
    public void clientTickIsDispatchedOnlyToEnabledModules() {
        manager.registerAll(alpha, beta);

        manager.onClientTick();
        assertEquals(0, alpha.getTickCount());
        assertEquals(0, beta.getTickCount());

        alpha.setEnabled(true);
        manager.onClientTick();
        manager.onClientTick();
        beta.setEnabled(true);
        alpha.setEnabled(false);
        manager.onClientTick();

        assertEquals(2, alpha.getTickCount());
        assertEquals(1, beta.getTickCount());
    }

    @Test
    public void unregisteringWhileHandlingAKeyDoesNotBreakDispatch() {
        TestModule first = new TestModule("First", ModuleCategory.MISC, new Keybind(Keyboard.KEY_F));
        first.onEnableAction = () -> {
            manager.unregister(beta);
            manager.register(gamma);
        };
        manager.registerAll(first, beta);

        manager.onKeyPressed(Keyboard.KEY_F);

        assertTrue(first.isEnabled());
        assertFalse(beta.isEnabled());
        assertNull(manager.getModuleByName("Beta"));
        assertSame(gamma, manager.getModuleByName("Gamma"));
        assertEquals(2, manager.getModuleCount());
        assertSame(first, manager.getModules().get(0));
        assertSame(gamma, manager.getModules().get(1));
    }
}
