package org.magiclib.util.internal

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.ModSpecAPI
import org.magiclib.ReflectionUtils.getFieldsMatching
import org.magiclib.util.api.doesFileExist
import org.magiclib.util.api.getActualHull
import org.magiclib.util.api.isSkin

/**
 * Sets the missing source mod field on modded hulls skins by finding the enabled mod which contains the skin's `.skin` file and using reflection to set the field
 *
 * In the base-game, modded ship skins never have a source mod. This is used to fix that.
 */
internal object AssignHullSkinSourceMod {
    private val log = Global.getLogger(this::class.java)

    fun assignHullSkinSourceMods() {
        log.info("Assigning modded hull skin source mods (if present)...")

        val settings = Global.getSettings()
        val mods = settings.modManager.enabledModsCopy
        var count = 0

        val skinGroups = settings.allShipHullSpecs
            .filter { it.sourceMod == null && it.isSkin() } // Only include skins without source mods.
            .groupBy { it.getActualHull() } // Group default (D) hulls together with their non default (D) hull to avoid an extra check as we know they come from the same mod already.

        for ((skin, hulls) in skinGroups) {
            // Base game skins typically have full paths, modded skins typically have relative paths.
            if (!skin.shipFilePath.startsWith("data/hulls/")) continue // This indicates this is a base hull skin, no need to do anything with it.

            val mod = mods.firstOrNull { settings.doesFileExist(skin.shipFilePath, it.id) }
            if (mod == null) {
                log.info("Could not find a source mod for '${skin.hullId}' at path '${skin.shipFilePath}'.")
                continue
            }

            for (hull in hulls) { // Apply the sourceMod to both the default (D) hull and non default (D) hull.
                val field = hull.getFieldsMatching(type = ModSpecAPI::class.java).firstOrNull() ?: continue
                field.set(hull, mod)
                log.info("Assigned source mod '${mod.id}' to hull skin '${hull.hullId}'.")
                count++
            }
        }

        if (count > 0)
            log.info("Set source mods for $count hull skins.")
        else
            log.info("None present, no changes made")
    }
}