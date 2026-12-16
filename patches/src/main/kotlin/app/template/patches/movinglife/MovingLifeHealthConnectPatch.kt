package app.template.patches.movinglife

import app.morphe.patcher.patch.resourcePatch
import app.template.patches.shared.Constants.MOVINGLIFE_COMPATIBILITY
import org.w3c.dom.Element

private val EXTRA_HEALTH_PERMISSIONS = listOf(
    "android.permission.health.WRITE_LEAN_BODY_MASS",
    "android.permission.health.WRITE_BONE_MASS",
    "android.permission.health.WRITE_BODY_WATER_MASS",
    "android.permission.health.WRITE_BASAL_METABOLIC_RATE",
)

/**
 * Adds missing Android Health Connect body-composition permissions (lean mass, bone mass,
 * body water, and BMR) alongside MovingLife's existing weight and body-fat permissions.
 */
@Suppress("unused")
val movingLifeHealthConnectPatch = resourcePatch(
    name = "Expanded Health Connect permissions",
    description = "Declares Health Connect write permissions for Lean Body Mass, Bone Mass, Body Water, and BMR in MovingLife.",
    default = true,
) {
    compatibleWith(MOVINGLIFE_COMPATIBILITY)

    execute {
        document("AndroidManifest.xml").use { doc ->
            val manifestNode = doc.documentElement ?: return@use
            val existing = doc.getElementsByTagName("uses-permission")
            val existingNames = (0 until existing.length).mapNotNull { i ->
                (existing.item(i) as? Element)?.getAttribute("android:name")
            }.toHashSet()

            for (perm in EXTRA_HEALTH_PERMISSIONS) {
                if (perm in existingNames) continue
                val el = doc.createElement("uses-permission")
                el.setAttribute("android:name", perm)
                manifestNode.appendChild(el)
            }
        }
    }
}
