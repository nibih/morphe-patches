package app.template.patches.clue

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.patch.stringOption
import app.template.patches.shared.Constants.CLUE_COMPATIBILITY
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import org.w3c.dom.Element

private const val WIDGET_BRIDGE_CLASS = "Lapp/template/extension/ClueWidgetBridge;"

private val WidgetThemeGetterFingerprint = Fingerprint(
    custom = { method: Method, classDef: ClassDef ->
        classDef.type == WIDGET_BRIDGE_CLASS && method.name == "readTheme"
    },
)

private val WidgetMainActivityOnCreateFingerprint = Fingerprint(
    definingClass = "Lcom/helloclue/ui/MainActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private val CurrentCycleResponseConstructorFingerprint = Fingerprint(
    definingClass = "Lcom/helloclue/cycleviewbase/data/model/CurrentCycleResponse;",
    name = "<init>",
    returnType = "V",
    parameters = listOf(
        "Ljava/util/List;",
        "Lcom/helloclue/model/cycles/Cycle;",
        "Lcom/helloclue/model/cycles/Analysis;",
        "Ljava/lang/String;",
        "Ljava/util/List;",
        "Lcom/helloclue/cycleviewbase/data/model/PeriodConfirmation;",
    ),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
)

private val SymptomPredictionResponseConstructorFingerprint = Fingerprint(
    definingClass = "Lcom/helloclue/predictions/data/model/SymptomPredictionResponse;",
    name = "<init>",
    returnType = "V",
    parameters = listOf("Ljava/util/List;", "Ljava/util/List;"),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
)

private val AnalysisConstructorFingerprint = Fingerprint(
    definingClass = "Lcom/helloclue/model/cycles/Analysis;",
    name = "<init>",
    returnType = "V",
    parameters = listOf(
        "Ljava/lang/Integer;",
        "Ljava/lang/Integer;",
        "Ljava/lang/Integer;",
        "Ljava/lang/Integer;",
    ),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
)

private data class WidgetPalette(
    val bgSolid: String,
    val bgStroke: String,
    val titleColor: String,
    val subtitleColor: String,
    val bodyColor: String,
    val mutedColor: String,
    val badgeBg: String,
    val badgeTextColor: String,
    val useShadow: Boolean,
)

private fun paletteFor(theme: String): WidgetPalette = when (theme) {
    "dark" -> WidgetPalette(
        bgSolid = "#EB1E1E24",
        bgStroke = "#2EFFFFFF",
        titleColor = "#FFFCFCF8",
        subtitleColor = "#FFE86C6C",
        bodyColor = "#E6FCFCF8",
        mutedColor = "#99FCFCF8",
        badgeBg = "#331C7898",
        badgeTextColor = "#FF88D8F4",
        useShadow = false,
    )
    "transparent" -> WidgetPalette(
        bgSolid = "#00000000",
        bgStroke = "#00000000",
        titleColor = "#FFFFFFFF",
        subtitleColor = "#FFE86C6C",
        bodyColor = "#E6FFFFFF",
        mutedColor = "#B3FFFFFF",
        badgeBg = "#331C7898",
        badgeTextColor = "#FF88D8F4",
        useShadow = true,
    )
    "material_you" -> WidgetPalette(
        bgSolid = "@android:color/system_neutral1_900",
        bgStroke = "@android:color/system_accent1_500",
        titleColor = "@android:color/system_neutral1_50",
        subtitleColor = "@android:color/system_accent1_200",
        bodyColor = "@android:color/system_neutral2_100",
        mutedColor = "@android:color/system_neutral2_300",
        badgeBg = "@android:color/system_accent1_700",
        badgeTextColor = "@android:color/system_accent1_50",
        useShadow = false,
    )
    else -> WidgetPalette(
        // Sampled directly from Clue's CycleView & Tracking widgets
        bgSolid = "#FFFCFCF8",
        bgStroke = "#FFE8E8E4",
        titleColor = "#FF343430",
        subtitleColor = "#FFE03034",
        bodyColor = "#FF343430",
        mutedColor = "#FF7C7878",
        badgeBg = "#1A1C7898",
        badgeTextColor = "#FF1C7898",
        useShadow = false,
    )
}

private fun shadowAttrs(p: WidgetPalette): String = if (p.useShadow) {
    """
        android:shadowColor="#66000000"
        android:shadowDy="1"
        android:shadowRadius="2""""
} else {
    ""
}

private fun buildWidgetBgXml(p: WidgetPalette) = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="${p.bgSolid}" />
    <corners android:radius="24dp" />
    <stroke android:width="1dp" android:color="${p.bgStroke}" />
</shape>
"""

private fun buildWidgetBadgeBgXml(p: WidgetPalette) = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="${p.badgeBg}" />
    <corners android:radius="14dp" />
</shape>
"""

private fun buildCompactLayoutXml(p: WidgetPalette): String {
    val sh = shadowAttrs(p)
    return """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/clue_compact_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/clue_better_widget_bg"
    android:gravity="center_vertical"
    android:orientation="horizontal"
    android:paddingLeft="14dp"
    android:paddingTop="10dp"
    android:paddingRight="16dp"
    android:paddingBottom="10dp">

    <ImageView
        android:id="@+id/clue_compact_ring"
        android:layout_width="44dp"
        android:layout_height="44dp"
        android:layout_marginRight="12dp"
        android:contentDescription="Cycle ring"
        android:scaleType="fitCenter"
        android:src="@drawable/ic_clue_logo_widget" />

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_weight="1"
        android:orientation="vertical"
        android:paddingRight="10dp">

        <TextView
            android:id="@+id/clue_compact_title"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:ellipsize="end"
            android:includeFontPadding="false"
            android:maxLines="1"$sh
            android:text="Clue"
            android:textColor="${p.titleColor}"
            android:textSize="14sp"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/clue_compact_subtitle"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="2dp"
            android:ellipsize="end"
            android:includeFontPadding="false"
            android:maxLines="1"$sh
            android:text="Open Clue once to sync"
            android:textColor="${p.subtitleColor}"
            android:textSize="12sp" />

        <ImageView
            android:id="@+id/clue_compact_bar"
            android:layout_width="match_parent"
            android:layout_height="7dp"
            android:layout_marginTop="5dp"
            android:contentDescription="Cycle timeline"
            android:scaleType="fitXY" />
    </LinearLayout>

    <TextView
        android:id="@+id/clue_compact_badge"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:background="@drawable/clue_better_widget_badge_bg"
        android:ellipsize="end"
        android:includeFontPadding="false"
        android:maxLines="1"
        android:paddingLeft="10dp"
        android:paddingTop="4dp"
        android:paddingRight="10dp"
        android:paddingBottom="4dp"
        android:text=""
        android:textColor="${p.badgeTextColor}"
        android:textSize="11sp"
        android:textStyle="bold"
        android:visibility="gone" />
</LinearLayout>
"""
}

private fun buildDiscreetLayoutXml(p: WidgetPalette): String {
    val sh = shadowAttrs(p)
    return """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/clue_discreet_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/clue_better_widget_bg"
    android:gravity="center"
    android:orientation="horizontal"
    android:paddingLeft="14dp"
    android:paddingTop="8dp"
    android:paddingRight="14dp"
    android:paddingBottom="8dp">

    <TextView
        android:id="@+id/clue_discreet_text"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:ellipsize="end"
        android:includeFontPadding="false"
        android:maxLines="1"$sh
        android:text="--"
        android:textColor="${p.titleColor}"
        android:textSize="14sp"
        android:textStyle="bold" />
</LinearLayout>
"""
}

private fun buildDashboardLayoutXml(p: WidgetPalette): String {
    val sh = shadowAttrs(p)
    return """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/clue_dash_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/clue_better_widget_bg"
    android:gravity="center_vertical"
    android:orientation="horizontal"
    android:paddingLeft="14dp"
    android:paddingTop="14dp"
    android:paddingRight="16dp"
    android:paddingBottom="14dp">

    <ImageView
        android:id="@+id/clue_dash_ring"
        android:layout_width="92dp"
        android:layout_height="92dp"
        android:layout_marginRight="14dp"
        android:contentDescription="Cycle ring"
        android:scaleType="fitCenter"
        android:src="@drawable/ic_clue_logo_widget" />

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_weight="1"
        android:orientation="vertical">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:gravity="center_vertical"
            android:orientation="horizontal">

            <TextView
                android:id="@+id/clue_dash_header"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:ellipsize="end"
                android:includeFontPadding="false"
                android:maxLines="1"
                android:paddingRight="8dp"$sh
                android:text="Clue Dashboard"
                android:textColor="${p.titleColor}"
                android:textSize="16sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/clue_dash_badge"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:background="@drawable/clue_better_widget_badge_bg"
                android:ellipsize="end"
                android:includeFontPadding="false"
                android:maxLines="1"
                android:paddingLeft="10dp"
                android:paddingTop="4dp"
                android:paddingRight="10dp"
                android:paddingBottom="4dp"
                android:text=""
                android:textColor="${p.badgeTextColor}"
                android:textSize="11sp"
                android:textStyle="bold"
                android:visibility="gone" />
        </LinearLayout>

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="8dp"
            android:orientation="horizontal">

            <LinearLayout
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:orientation="vertical"
                android:paddingRight="6dp">

                <TextView
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:ellipsize="end"
                    android:includeFontPadding="false"
                    android:maxLines="1"
                    android:text="NEXT PERIOD"
                    android:textColor="${p.mutedColor}"
                    android:textSize="10sp"
                    android:textStyle="bold" />

                <TextView
                    android:id="@+id/clue_dash_period"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="3dp"
                    android:ellipsize="end"
                    android:includeFontPadding="false"
                    android:maxLines="1"$sh
                    android:text="Open Clue once to sync"
                    android:textColor="${p.bodyColor}"
                    android:textSize="12sp"
                    android:textStyle="bold" />
            </LinearLayout>

            <LinearLayout
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:orientation="vertical"
                android:paddingLeft="6dp">

                <TextView
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:ellipsize="end"
                    android:includeFontPadding="false"
                    android:maxLines="1"
                    android:text="CYCLE &amp; FERTILITY"
                    android:textColor="${p.mutedColor}"
                    android:textSize="10sp"
                    android:textStyle="bold" />

                <TextView
                    android:id="@+id/clue_dash_fertile"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="3dp"
                    android:ellipsize="end"
                    android:includeFontPadding="false"
                    android:maxLines="1"$sh
                    android:text="--"
                    android:textColor="${p.bodyColor}"
                    android:textSize="12sp"
                    android:textStyle="bold" />
            </LinearLayout>
        </LinearLayout>

        <ImageView
            android:id="@+id/clue_dash_bar"
            android:layout_width="match_parent"
            android:layout_height="8dp"
            android:layout_marginTop="8dp"
            android:contentDescription="Cycle timeline"
            android:scaleType="fitXY" />

        <TextView
            android:id="@+id/clue_dash_footer"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="6dp"
            android:ellipsize="end"
            android:includeFontPadding="false"
            android:maxLines="1"$sh
            android:text=""
            android:textColor="${p.subtitleColor}"
            android:textSize="11sp" />
    </LinearLayout>
</LinearLayout>
"""
}

private const val COMPACT_WIDGET_INFO_XML = """<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:initialLayout="@layout/clue_compact_widget"
    android:minHeight="64dp"
    android:minResizeHeight="56dp"
    android:minResizeWidth="180dp"
    android:minWidth="300dp"
    android:resizeMode="horizontal|vertical"
    android:targetCellHeight="1"
    android:targetCellWidth="5"
    android:updatePeriodMillis="1800000"
    android:widgetCategory="home_screen" />
"""

private const val DISCREET_WIDGET_INFO_XML = """<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:initialLayout="@layout/clue_discreet_widget"
    android:minHeight="52dp"
    android:minResizeHeight="44dp"
    android:minResizeWidth="110dp"
    android:minWidth="250dp"
    android:resizeMode="horizontal|vertical"
    android:targetCellHeight="1"
    android:targetCellWidth="4"
    android:updatePeriodMillis="1800000"
    android:widgetCategory="home_screen" />
"""

private const val DASHBOARD_WIDGET_INFO_XML = """<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:initialLayout="@layout/clue_dashboard_widget"
    android:minHeight="144dp"
    android:minResizeHeight="110dp"
    android:minResizeWidth="220dp"
    android:minWidth="300dp"
    android:resizeMode="horizontal|vertical"
    android:targetCellHeight="2"
    android:targetCellWidth="5"
    android:updatePeriodMillis="1800000"
    android:widgetCategory="home_screen" />
"""

/**
 * Adds three full-width Clue-styled home-screen widgets (Clue Compact, Clue Dashboard, and
 * Clue Discreet) while leaving Clue's built-in widgets untouched at their native sizes.
 */
@Suppress("unused")
val clueBetterWidgetsPatch = bytecodePatch(
    name = "Better widgets",
    description = "Adds full-width Clue-styled widgets (Clue Compact, Clue Dashboard with phase, fertile window & symptom predictions, and Clue Discreet) without altering built-in widgets.",
    default = false,
) {
    compatibleWith(CLUE_COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    val widgetTheme by stringOption(
        key = "widgetTheme",
        default = "clue",
        values = mapOf(
            "Clue Native (default)" to "clue",
            "Clue Dark" to "dark",
            "Transparent" to "transparent",
            "Material You (Android 12+)" to "material_you",
        ),
        title = "Widget theme",
        description = "Visual style for the custom Clue widgets.",
        required = true,
    )

    dependsOn(
        resourcePatch {
            execute {
                val themeKey = widgetTheme ?: "clue"
                val palette = paletteFor(themeKey)

                // Write custom widget drawables, layouts, and provider info XMLs (leave built-in widgets untouched).
                val resDir = this["res", false]
                mapOf(
                    "drawable/clue_better_widget_bg.xml" to buildWidgetBgXml(palette),
                    "drawable/clue_better_widget_badge_bg.xml" to buildWidgetBadgeBgXml(palette),
                    "layout/clue_compact_widget.xml" to buildCompactLayoutXml(palette),
                    "layout/clue_discreet_widget.xml" to buildDiscreetLayoutXml(palette),
                    "layout/clue_dashboard_widget.xml" to buildDashboardLayoutXml(palette),
                    "xml/clue_compact_widget_info.xml" to COMPACT_WIDGET_INFO_XML,
                    "xml/clue_discreet_widget_info.xml" to DISCREET_WIDGET_INFO_XML,
                    "xml/clue_dashboard_widget_info.xml" to DASHBOARD_WIDGET_INFO_XML,
                ).forEach { (relPath, content) ->
                    val target = resDir.resolve(relPath)
                    target.parentFile?.mkdirs()
                    target.writeText(content)
                }

                // 3. Register all three custom AppWidgetProvider receivers in AndroidManifest.xml.
                document("AndroidManifest.xml").use { doc ->
                    val appNode = doc.getElementsByTagName("application").item(0) as? Element ?: return@use

                    fun addWidgetReceiver(className: String, label: String, infoResource: String) {
                        val existing = doc.getElementsByTagName("receiver")
                        val alreadyAdded = (0 until existing.length).any { i ->
                            (existing.item(i) as? Element)?.getAttribute("android:name") == className
                        }
                        if (alreadyAdded) return

                        val receiver = doc.createElement("receiver")
                        receiver.setAttribute("android:name", className)
                        receiver.setAttribute("android:exported", "true")
                        receiver.setAttribute("android:label", label)

                        val filter = doc.createElement("intent-filter")
                        val action = doc.createElement("action")
                        action.setAttribute("android:name", "android.appwidget.action.APPWIDGET_UPDATE")
                        filter.appendChild(action)
                        receiver.appendChild(filter)

                        val meta = doc.createElement("meta-data")
                        meta.setAttribute("android:name", "android.appwidget.provider")
                        meta.setAttribute("android:resource", infoResource)
                        receiver.appendChild(meta)

                        appNode.appendChild(receiver)
                    }

                    addWidgetReceiver(
                        className = "app.template.extension.ClueCompactWidgetProvider",
                        label = "Clue Compact",
                        infoResource = "@xml/clue_compact_widget_info",
                    )
                    addWidgetReceiver(
                        className = "app.template.extension.ClueDashboardWidgetProvider",
                        label = "Clue Dashboard",
                        infoResource = "@xml/clue_dashboard_widget_info",
                    )
                    addWidgetReceiver(
                        className = "app.template.extension.ClueDiscreetWidgetProvider",
                        label = "Clue Discreet",
                        infoResource = "@xml/clue_discreet_widget_info",
                    )
                }
            }
        },
    )

    execute {
        WidgetMainActivityOnCreateFingerprint.methodOrNull?.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $WIDGET_BRIDGE_CLASS->init(Landroid/content/Context;)V",
        )

        val themeKey = widgetTheme ?: "clue"
        WidgetThemeGetterFingerprint.methodOrNull?.addInstructions(
            0,
            """
                const-string v0, "$themeKey"
                return-object v0
            """.trimIndent(),
        )

        CurrentCycleResponseConstructorFingerprint.methodOrNull?.apply {
            addInstruction(
                instructions.lastIndex,
                "invoke-static/range { p0 .. p0 }, $WIDGET_BRIDGE_CLASS->onCurrentCycle(Ljava/lang/Object;)V",
            )
        }

        SymptomPredictionResponseConstructorFingerprint.methodOrNull?.apply {
            addInstruction(
                instructions.lastIndex,
                "invoke-static/range { p0 .. p0 }, $WIDGET_BRIDGE_CLASS->onSymptomPredictions(Ljava/lang/Object;)V",
            )
        }

        AnalysisConstructorFingerprint.methodOrNull?.apply {
            addInstruction(
                instructions.lastIndex,
                "invoke-static/range { p0 .. p0 }, $WIDGET_BRIDGE_CLASS->onAnalysis(Ljava/lang/Object;)V",
            )
        }
    }
}
