package org.magiclib.util.ui

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin
import com.fs.starfarer.api.combat.ShipAPI
import com.fs.starfarer.api.input.InputEventAPI
import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.UIPanelAPI
import com.fs.starfarer.combat.CombatState
import com.fs.state.AppDriver
import org.lazywizard.lazylib.ext.minus
import org.lazywizard.lazylib.ext.rotate
import org.lwjgl.opengl.GL11.*
import org.lwjgl.opengl.GL13.*
import org.lwjgl.opengl.GL15.*
import org.lwjgl.util.vector.Vector2f
import org.magiclib.ReflectionUtils.getFieldsMatching
import org.magiclib.ReflectionUtils.invoke
import org.magiclib.kotlin.internal.ExtendableCustomUIPanelPlugin
import org.magiclib.kotlin.internal.ExtendableCustomUIPanelPlugin.Companion.CustomPanel
import org.magiclib.kotlin.internal.ExtendableCustomUIPanelPlugin.Companion.anchorInBottomLeftOfParent
import org.magiclib.kotlin.internal.centerX
import org.magiclib.kotlin.internal.centerY
import org.magiclib.util.internal.MiscellaneousUtil.armorAtCell
import org.magiclib.util.internal.MiscellaneousUtil.interpolateColorNicely
import org.magiclib.util.internal.MiscellaneousUtil.weakestArmorRegion
import java.awt.Color
import kotlin.math.max
import kotlin.math.min

/**
 * Adds a small paperdoll-style panel to the combat ship info tooltip, showing each
 * module's position and armor/hull health as a colored miniature sprite.
 *
 * Only activates for the player ship if it has modules and its hull spec carries the
 * paperdoll opt-in tag [TAG_ID]. Skips re-adding the panel if one is already present.
 */
class PaperdollUIPanelAdder: BaseEveryFrameCombatPlugin() {
    companion object {
        const val TAG_ID = "ML_showModulePaperdoll"
    }

    private val noHPColor = Color(200, 30, 30, 255)
    private val fullHPColor = Color(120, 230, 0, 255)

    protected fun getPaperdollRotation(ship: ShipAPI): Float = ship.facing - 90f

    override fun advance(amount: Float, events: MutableList<InputEventAPI>?) {
        val engine = Global.getCombatEngine() ?: return
        val playerShip =  engine.playerShip ?: return
        if(!playerShip.isShipWithModules) return
        val runWithAll = playerShip.hullSpec.hasTag(TAG_ID)
        if(!runWithAll && playerShip.childModulesCopy.none { it.hullSpec.hasTag(TAG_ID) }) return

        val state = AppDriver.getInstance().currentState as? CombatState ?: return
        val shipInfo = state.invoke("getShipInfo") as UIPanelAPI

        val uiElements = shipInfo.childrenCopy2
        if (uiElements.any { it is CustomPanelAPI && it.plugin is ExtendableCustomUIPanelPlugin }) return // return if added
        val shipField = shipInfo.getFieldsMatching(fieldAssignableTo = ShipAPI::class.java)[0]

        shipInfo.CustomPanel(200f, 200f) { plugin ->
            anchorInBottomLeftOfParent()

            plugin.render { alpha ->
                val ship = shipField.get(shipInfo) as? ShipAPI ?: return@render
                if (!ship.isShipWithModules) return@render
                val shipRunWithAll = ship.hullSpec.hasTag(TAG_ID)
                if (!shipRunWithAll && ship.childModulesCopy.none { it.hullSpec.hasTag(TAG_ID) }) return@render

                val hullSize = if (ship.isStationModule) ShipAPI.HullSize.CRUISER else ship.hullSize
                val targetWidth = ( hullSize.ordinal / 5f ) * 170f
                val moduleScaleFactor = min(targetWidth / max(ship.spriteAPI.width, ship.spriteAPI.height), 2f)

                val shipSprite = ship.spriteAPI
                val shipOffset = if (ship.visualBounds != null) Vector2f() else Vector2f(
                    if (shipSprite.centerX != -1f) shipSprite.centerX - shipSprite.width / 2f else 0f,
                    if (shipSprite.centerY != -1f) shipSprite.centerY - shipSprite.height / 2f else 0f
                )

                initRendering()
                glPushMatrix()
                glTranslatef(centerX, centerY, 0f)
                glRotatef(getPaperdollRotation(ship), 0f, 0f, 1f)
                glScalef(moduleScaleFactor, moduleScaleFactor, 1f)

                for(module in ship.childModulesCopy){
                    if (module.hitpoints <= 0f) continue
                    if(!shipRunWithAll && !module.hullSpec.hasTag(TAG_ID)) continue

                    val localOffset = (module.location - ship.location).rotate(90f - ship.facing)

                    val armorHealthLevel = with(module.armorGrid) {
                        (armorAtCell(weakestArmorRegion()!!)!! + module.hitpoints) / (armorRating + module.maxHitpoints)
                    }

                    val moduleSprite = module.spriteAPI
                    val prevAngle = moduleSprite.angle
                    val prevColor = moduleSprite.color
                    val prevAlpha = moduleSprite.alphaMult
                    val prevBlendSrc = moduleSprite.blendSrc
                    val prevBlendDest = moduleSprite.blendDest
                    try {
                        moduleSprite.angle = module.facing - ship.facing
                        moduleSprite.color = interpolateColorNicely(noHPColor, fullHPColor, armorHealthLevel)
                        moduleSprite.alphaMult = 0.75f * alpha
                        moduleSprite.setNormalBlend()
                        moduleSprite.renderAtCenter(localOffset.x + shipOffset.x, localOffset.y + shipOffset.y)
                    } finally {
                        moduleSprite.angle = prevAngle
                        moduleSprite.color = prevColor
                        moduleSprite.alphaMult = prevAlpha
                        moduleSprite.setBlendFunc(prevBlendSrc, prevBlendDest)
                    }
                }

                glPopMatrix()
                glPopAttrib()
            }
        }
    }

    private fun initRendering(){
        // Save GL state (includes texture, blend, matrix modes, texenv, etc.)
        glPushAttrib(GL_ALL_ATTRIB_BITS)
        // Use GL_COMBINE to allow arbitrary uniform colors
        glTexEnvi(GL_TEXTURE_ENV, GL_TEXTURE_ENV_MODE, GL_COMBINE)

        // RGB Combine -> Use Primary Color (from glColor, set internally by spriteAPI.render based on spriteAPI.color)
        glTexEnvi(GL_TEXTURE_ENV, GL_COMBINE_RGB, GL_REPLACE)
        glTexEnvi(GL_TEXTURE_ENV, GL_SRC0_RGB, GL_PRIMARY_COLOR)
        glTexEnvi(GL_TEXTURE_ENV, GL_OPERAND0_RGB, GL_SRC_COLOR)

        // Alpha Combine -> Modulate Texture Alpha * Primary Color Alpha (from glColor)
        glTexEnvi(GL_TEXTURE_ENV, GL_COMBINE_ALPHA, GL_MODULATE)
        glTexEnvi(GL_TEXTURE_ENV, GL_SRC0_ALPHA, GL_TEXTURE)
        glTexEnvi(GL_TEXTURE_ENV, GL_OPERAND0_ALPHA, GL_SRC_ALPHA)
        glTexEnvi(GL_TEXTURE_ENV, GL_SRC1_ALPHA, GL_PRIMARY_COLOR)
        glTexEnvi(GL_TEXTURE_ENV, GL_OPERAND1_ALPHA, GL_SRC_ALPHA)
    }
}