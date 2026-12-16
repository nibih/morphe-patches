package app.template.patches.movinglife

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.stringOption
import app.template.patches.shared.Constants.MOVINGLIFE_COMPATIBILITY
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method

private const val THEME_ENGINE_CLASS = "Lapp/template/extension/MovingLifeThemeEngine;"
private const val FITNESS_LAB_CLASS = "Lapp/template/extension/MovingLifeFitnessLab;"

private fun themeGetterFingerprint(methodName: String) = Fingerprint(
    custom = { method: Method, classDef: ClassDef ->
        classDef.type == THEME_ENGINE_CLASS && method.name == methodName
    },
)

private val BaseActivityOnCreateFingerprint = Fingerprint(
    definingClass = "Lcom/moving/movinglife/base/BaseActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private val HomeActivityOnCreateFingerprint = Fingerprint(
    definingClass = "Lcom/moving/movinglife/ui/home/HomeActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private val HomeActivityOnResumeFingerprint = Fingerprint(
    definingClass = "Lcom/moving/movinglife/ui/home/HomeActivity;",
    name = "onResume",
    returnType = "V",
    parameters = emptyList(),
)

/**
 * Revamps MovingLife into a Whoop/Oura-style Dark / AMOLED Fitness Lab with global dark restyling
 * across every screen, glowing Body Score rings, EMA area trend chart, 8-electrode segmental
 * silhouette heatmap, 6-age comparison bars, 4-compartment conservation bar, and Smart Plan Coach.
 */
@Suppress("unused")
val movingLifeUiRevampPatch = bytecodePatch(
    name = "MovingLife 2.0 Fitness Lab UI",
    description = "Revamps MovingLife with a global Dark/AMOLED theme and a 4-tab MovingLife 2.0 Fitness Lab (Overview, Interactive Trends & Export, Body Lab with US Navy Tape Fusion & 8-electrode heatmap, Macro Coach, and Live Settings).",
    default = true,
) {
    compatibleWith(MOVINGLIFE_COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    val themeStyle by stringOption(
        key = "themeStyle",
        default = "amoled",
        values = mapOf(
            "AMOLED Black (recommended)" to "amoled",
            "Midnight Charcoal" to "midnight",
            "Slate Dark" to "slate",
        ),
        title = "Dark surface style",
        description = "Default dark surface style (can also be switched live inside MovingLife 2.0 Settings).",
        required = true,
    )

    val accentColor by stringOption(
        key = "accentColor",
        default = "cyan",
        values = mapOf(
            "Electric Cyan (default)" to "cyan",
            "Emerald Green" to "emerald",
            "Pulse Coral" to "coral",
            "Hyper Violet" to "violet",
            "Solar Gold" to "gold",
        ),
        title = "Accent color",
        description = "Default glow and chart accent color (can also be switched live inside MovingLife 2.0 Settings).",
        required = true,
    )

    val startInLab by booleanOption(
        key = "startInLab",
        default = true,
        title = "Launch directly into MovingLife 2.0",
        description = "Open directly into the 4-tab MovingLife 2.0 Fitness Lab (you can switch to Classic view anytime with 1 tap).",
        required = true,
    )

    execute {
        mapOf(
            "readThemeStyle" to (themeStyle ?: "amoled"),
            "readAccent" to (accentColor ?: "cyan"),
            "readStartInLab" to (startInLab != false).toString(),
        ).forEach { (methodName, value) ->
            themeGetterFingerprint(methodName).methodOrNull?.addInstructions(
                0,
                """
                    const-string v0, "$value"
                    return-object v0
                """.trimIndent(),
            )
        }

        fun hookAtReturns(fp: Fingerprint, smaliCall: String) {
            val method = fp.methodOrNull ?: return
            val retIndices = method.instructions.indices.filter { idx ->
                method.instructions[idx].opcode == Opcode.RETURN_VOID
            }
            for (retIdx in retIndices.asReversed()) {
                method.addInstructions(retIdx, smaliCall)
            }
        }

        hookAtReturns(
            BaseActivityOnCreateFingerprint,
            "invoke-static/range { p0 .. p0 }, $THEME_ENGINE_CLASS->applyGlobalDarkTheme(Landroid/app/Activity;)V",
        )
        hookAtReturns(
            HomeActivityOnCreateFingerprint,
            "invoke-static/range { p0 .. p0 }, $FITNESS_LAB_CLASS->attachToHome(Landroid/app/Activity;)V",
        )
        hookAtReturns(
            HomeActivityOnResumeFingerprint,
            "invoke-static/range { p0 .. p0 }, $FITNESS_LAB_CLASS->refreshIfAttached(Landroid/app/Activity;)V",
        )
    }
}
