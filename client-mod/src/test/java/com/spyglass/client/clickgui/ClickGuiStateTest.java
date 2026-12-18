package com.spyglass.client.clickgui;

import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.ModuleManager;
import com.spyglass.client.module.TestModule;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ClickGuiStateTest {
    private ModuleManager modules;
    private TestModule aura;
    private TestModule sprint;
    private TestModule fullbright;
    private TestModule theme;
    private ClickGuiState state;

    @Before
    public void setUp() {
        modules = new ModuleManager();
        aura = new TestModule("Aura", ModuleCategory.COMBAT);
        sprint = new TestModule("Sprint Assist", ModuleCategory.MOVEMENT);
        fullbright = new TestModule("Fullbright", ModuleCategory.RENDER);
        theme = new TestModule("Theme Lab", ModuleCategory.RENDER);
        modules.registerAll(aura, sprint, fullbright, theme);
        state = new ClickGuiState(modules);
    }

    @Test
    public void opensOnFirstPopulatedCategoryWithFirstModuleSelected() {
        assertEquals(ModuleCategory.COMBAT, state.getSelectedCategory());
        assertEquals(Arrays.asList(aura), state.getVisibleModules());
        assertSame(aura, state.getSelectedModule());
        assertEquals("", state.getSearchQuery());
        assertFalse(state.isSearchActive());
    }

    @Test
    public void emptyManagerLeavesSelectionEmptyAndRejectsNulls() {
        ClickGuiState empty = new ClickGuiState(new ModuleManager());
        assertEquals(ModuleCategory.COMBAT, empty.getSelectedCategory());
        assertTrue(empty.getVisibleModules().isEmpty());
        assertNull(empty.getSelectedModule());
        empty.moveSelection(1);
        assertNull(empty.getSelectedModule());
        assertThrows(NullPointerException.class, () -> new ClickGuiState(null));
        assertThrows(NullPointerException.class, () -> state.selectCategory(null));
        assertThrows(NullPointerException.class, () -> state.setSearchQuery(null));
    }

    @Test
    public void categorySwitchShowsRegisteredOrderAndSelectsFirstVisible() {
        state.setSearchQuery("anything");
        state.selectCategory(ModuleCategory.RENDER);

        assertEquals("", state.getSearchQuery());
        assertEquals(Arrays.asList(fullbright, theme), state.getVisibleModules());
        assertSame(fullbright, state.getSelectedModule());
        state.selectCategory(ModuleCategory.PLAYER);
        assertTrue(state.getVisibleModules().isEmpty());
        assertNull(state.getSelectedModule());
    }

    @Test
    public void searchIsGlobalCaseInsensitiveAcrossNameDescriptionAndCategory() {
        state.selectCategory(ModuleCategory.RENDER);

        state.setSearchQuery("  bRiGhT ");
        assertTrue(state.isSearchActive());
        assertEquals("  bRiGhT ", state.getSearchQuery());
        assertEquals(Arrays.asList(fullbright), state.getVisibleModules());
        assertSame(fullbright, state.getSelectedModule());

        state.setSearchQuery("sprint");
        assertEquals(Arrays.asList(sprint), state.getVisibleModules());
        assertSame(sprint, state.getSelectedModule());

        state.setSearchQuery("combat");
        assertEquals(Arrays.asList(aura), state.getVisibleModules());
        assertSame(aura, state.getSelectedModule());

        state.setSearchQuery("test module description");
        assertEquals(Arrays.asList(aura, sprint, fullbright, theme), state.getVisibleModules());
        assertSame(aura, state.getSelectedModule());

        state.setSearchQuery("zzz-no-match");
        assertTrue(state.getVisibleModules().isEmpty());
        assertNull(state.getSelectedModule());
    }

    @Test
    public void clearingSearchRestoresSelectedCategoryAndSelection() {
        state.selectCategory(ModuleCategory.MOVEMENT);
        state.setSearchQuery("full");
        assertSame(fullbright, state.getSelectedModule());

        state.clearSearch();
        assertEquals(ModuleCategory.MOVEMENT, state.getSelectedCategory());
        assertEquals(Arrays.asList(sprint), state.getVisibleModules());
        assertSame(sprint, state.getSelectedModule());
    }

    @Test
    public void queryEditingSanitisesInputAndEnforcesMaximumLength() {
        state.appendSearchCharacter('F');
        state.appendSearchCharacter('u');
        state.appendSearchCharacter('l');
        state.appendSearchCharacter('l');
        assertEquals("Full", state.getSearchQuery());
        state.backspaceSearch();
        assertEquals("Ful", state.getSearchQuery());

        state.setSearchQuery("a\tb\u00e9c\n");
        assertEquals("abc", state.getSearchQuery());
        state.setSearchQuery("0123456789012345678901234567890123456789");
        assertEquals(ClickGuiState.MAX_SEARCH_LENGTH, state.getSearchQuery().length());
        state.appendSearchCharacter('x');
        assertEquals(ClickGuiState.MAX_SEARCH_LENGTH, state.getSearchQuery().length());
        state.clearSearch();
        state.backspaceSearch();
        assertEquals("", state.getSearchQuery());
    }

    @Test
    public void selectionCanOnlyChooseVisibleModulesAndKeyboardNavigationClamps() {
        state.selectCategory(ModuleCategory.RENDER);
        state.selectModule(aura);
        assertSame(fullbright, state.getSelectedModule());
        state.selectModule(theme);
        assertSame(theme, state.getSelectedModule());
        state.selectModule(null);
        assertSame(theme, state.getSelectedModule());

        state.moveSelection(10);
        assertSame(theme, state.getSelectedModule());
        state.moveSelection(-1);
        assertSame(fullbright, state.getSelectedModule());
        state.moveSelection(-100);
        assertSame(fullbright, state.getSelectedModule());

        state.selectCategory(ModuleCategory.COMBAT);
        state.moveSelection(1);
        assertSame(aura, state.getSelectedModule());
    }

    @Test
    public void visibleListsAreSnapshotsAndSearchResultsKeepRegistrationOrder() {
        state.setSearchQuery("a");
        java.util.List<Module> visible = state.getVisibleModules();
        assertThrows(UnsupportedOperationException.class, () -> visible.add(aura));
        assertEquals(Arrays.asList(aura, sprint, theme), visible);
        assertSame(aura, state.getSelectedModule());

        modules.register(new TestModule("Alpha", ModuleCategory.MISC));
        assertEquals(3, visible.size());
        assertEquals(4, state.getVisibleModules().size());
    }

    @Test
    public void clickGuiHandlerRequiresModuleManager() {
        assertThrows(NullPointerException.class, () -> new ClickGuiHandler(null));
    }
}
