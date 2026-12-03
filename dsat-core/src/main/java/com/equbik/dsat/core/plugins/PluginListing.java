package com.equbik.dsat.core.plugins;

import com.equbik.dsat.core.actions.ActionRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class PluginListing {

    /*
     * PluginListing class is the start-up listing: every plug-in with the file it came from and the actions it
     * brought, then the single actions (Action services, builder registrations) with their files
     */

    private PluginListing() {
    }

    public static List<String> lines(CorePluginRegistry plugins, ActionRegistry actions) {
        List<String> lines = new ArrayList<>();
        if (plugins.plugins().isEmpty()) {
            lines.add("DSAT plug-ins: none");
        } else {
            lines.add("DSAT plug-ins (" + plugins.plugins().size() + "):");
            for (CorePluginRegistry.Entry plugin : plugins.plugins()) {
                lines.add("  " + plugin.id() + "  " + CodeSources.describe(plugin.type()));
                if (!plugin.actions().isEmpty()) {
                    lines.add("    actions: " + String.join(", ", plugin.actions()));
                }
            }
        }
        List<ActionRegistry.Registered> single = actions.all().stream().filter(a -> a.provider() == null).toList();
        if (!single.isEmpty()) {
            lines.add("DSAT actions (" + single.size() + "):");
            for (ActionRegistry.Registered action : single) {
                lines.add("  " + action.executor() + ":" + action.name() + "  " + action.origin());
            }
        }
        return lines;
    }

}
