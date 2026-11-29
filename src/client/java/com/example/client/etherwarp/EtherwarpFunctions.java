package com.example.client.etherwarp;

import com.example.client.settings.CnmFunctions;

/**
 * Registers the route planner's functions so they get key bindings in the settings screen (/cnm).
 * Add every new route-planner function here. The ids must also be in the lang file
 * (src/client/resources/assets/template-mod/lang/en_us.json) as {@code key.template-mod.<id>}.
 */
public final class EtherwarpFunctions {
	private EtherwarpFunctions() {
	}

	public static void register() {
		CnmFunctions.register("set_a_look", "Set point A (block you look at)", () -> RouteActions.setPointLooked(true, RouteActions::chat));
		CnmFunctions.register("set_b_look", "Set point B (block you look at)", () -> RouteActions.setPointLooked(false, RouteActions::chat));
		CnmFunctions.register("set_a_here", "Set point A (block you stand on)", () -> RouteActions.setPointHere(true, RouteActions::chat));
		CnmFunctions.register("set_b_here", "Set point B (block you stand on)", () -> RouteActions.setPointHere(false, RouteActions::chat));
		CnmFunctions.register("plan", "Plan route", () -> RouteActions.plan(RouteActions::chat));
		CnmFunctions.register("clear", "Clear route", () -> RouteActions.clear(RouteActions::chat));
		// Deleting ALL saved routes is deliberately not a key binding: only /cnm CLEAR does it.
		CnmFunctions.register("save", "Save route", () -> SavedRoutes.save(RouteActions::chat));
		CnmFunctions.register("show_all", "Show all routes (saved + auto)", () -> ShowAll.show(RouteActions::chat));
		CnmFunctions.register("show_all_off", "Hide all routes (showall off)", () -> ShowAll.hide(RouteActions::chat));
	}
}