package com.spyglass.client.clickgui;

import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.ModuleManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Pure interaction model for the ClickGUI: category selection, live text
 * search, visible module list and selected module. No Minecraft or OpenGL types
 * are required, so navigation rules can be unit tested directly.
 */
public final class ClickGuiState {
    public static final int MAX_SEARCH_LENGTH = 32;

    private final ModuleManager moduleManager;
    private ModuleCategory selectedCategory;
    private String searchQuery = "";
    private Module selectedModule;

    public ClickGuiState(ModuleManager moduleManager) {
        this.moduleManager = Objects.requireNonNull(moduleManager, "Module manager must not be null");
        this.selectedCategory = firstPopulatedCategory();
        ensureSelection();
    }

    public ModuleManager getModuleManager() {
        return moduleManager;
    }

    public ModuleCategory getSelectedCategory() {
        return selectedCategory;
    }

    /**
     * Switches category and clears the search so the chosen category is shown.
     */
    public void selectCategory(ModuleCategory category) {
        Objects.requireNonNull(category, "Category must not be null");
        selectedCategory = category;
        searchQuery = "";
        selectedModule = null;
        ensureSelection();
    }

    public String getSearchQuery() {
        return searchQuery;
    }

    public boolean isSearchActive() {
        return !searchQuery.trim().isEmpty();
    }

    public void setSearchQuery(String query) {
        Objects.requireNonNull(query, "Search query must not be null");
        String cleaned = sanitise(query);
        searchQuery = cleaned;
        ensureSelection();
    }

    public void appendSearchCharacter(char character) {
        if (character < 32 || character > 126 || searchQuery.length() >= MAX_SEARCH_LENGTH) {
            return;
        }
        setSearchQuery(searchQuery + character);
    }

    public void backspaceSearch() {
        if (!searchQuery.isEmpty()) {
            setSearchQuery(searchQuery.substring(0, searchQuery.length() - 1));
        }
    }

    public void clearSearch() {
        setSearchQuery("");
    }

    /**
     * Visible modules: selected category in registration order, or global
     * case-insensitive name/description/category matches while searching.
     */
    public List<Module> getVisibleModules() {
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            return moduleManager.getModules(selectedCategory);
        }
        List<Module> matches = new ArrayList<Module>();
        for (Module module : moduleManager.getModules()) {
            if (module.getName().toLowerCase(Locale.ROOT).contains(query)
                    || module.getDescription().toLowerCase(Locale.ROOT).contains(query)
                    || module.getCategory().getDisplayName().toLowerCase(Locale.ROOT).contains(query)) {
                matches.add(module);
            }
        }
        return Collections.unmodifiableList(matches);
    }

    public Module getSelectedModule() {
        if (selectedModule != null && getVisibleModules().contains(selectedModule)) {
            return selectedModule;
        }
        ensureSelection();
        return selectedModule;
    }

    public void selectModule(Module module) {
        if (module == null || !getVisibleModules().contains(module)) {
            return;
        }
        selectedModule = module;
    }

    /**
     * Moves selection by a relative number of visible rows, clamped at both ends.
     */
    public void moveSelection(int delta) {
        List<Module> visible = getVisibleModules();
        if (visible.isEmpty()) {
            selectedModule = null;
            return;
        }
        int current = visible.indexOf(selectedModule);
        if (current < 0) {
            current = 0;
        }
        int next = Math.max(0, Math.min(visible.size() - 1, current + delta));
        selectedModule = visible.get(next);
    }

    private void ensureSelection() {
        List<Module> visible = getVisibleModules();
        if (visible.isEmpty()) {
            selectedModule = null;
        } else if (selectedModule == null || !visible.contains(selectedModule)) {
            selectedModule = visible.get(0);
        }
    }

    private ModuleCategory firstPopulatedCategory() {
        for (ModuleCategory category : ModuleCategory.values()) {
            if (!moduleManager.getModules(category).isEmpty()) {
                return category;
            }
        }
        return ModuleCategory.values()[0];
    }

    private static String sanitise(String query) {
        StringBuilder result = new StringBuilder();
        for (int index = 0; index < query.length() && result.length() < MAX_SEARCH_LENGTH; index++) {
            char character = query.charAt(index);
            if (character >= 32 && character <= 126) {
                result.append(character);
            }
        }
        return result.toString();
    }
}
