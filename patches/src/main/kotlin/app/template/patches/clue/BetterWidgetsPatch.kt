package app.template.patches.clue

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.template.patches.shared.Constants.CLUE_COMPATIBILITY
import com.android.tools.smali.dexlib2.AccessFlags
import org.w3c.dom.Element

private const val WIDGET_BRIDGE_CLASS = "Lapp/template/extension/ClueWidgetBridge;"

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

private const val WIDGET_BG_XML = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="#E61A1A24" />
    <corners android:radius="20dp" />
    <stroke android:width="1dp" android:color="#33FFFFFF" />
</shape>
"""

private const val COMPACT_WIDGET_LAYOUT_XML = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/clue_compact_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/clue_better_widget_bg"
    android:gravity="center_vertical"
    android:orientation="vertical"
    android:paddingLeft="14dp"
    android:paddingTop="8dp"
    android:paddingRight="14dp"
    android:paddingBottom="8dp">

    <TextView
        android:id="@+id/clue_compact_title"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:ellipsize="end"
        android:maxLines="1"
        android:text="Clue"
        android:textColor="#FFFFFFFF"
        android:textSize="14sp"
        android:textStyle="bold" />

    <TextView
        android:id="@+id/clue_compact_subtitle"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="2dp"
        android:ellipsize="end"
        android:maxLines="1"
        android:text="Open Clue once to sync"
        android:textColor="#CCFF8AB3"
        android:textSize="12sp" />
</LinearLayout>
"""

private const val DISCREET_WIDGET_LAYOUT_XML = """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/clue_discreet_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/clue_better_widget_bg"
    android:gravity="center"
    android:orientation="horizontal"
    android:paddingLeft="12dp"
    android:paddingTop="6dp"
    android:paddingRight="12dp"
    android:paddingBottom="6dp">

    <TextView
        android:id="@+id/clue_discreet_text"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:ellipsize="end"
        android:maxLines="1"
        android:text="--"
        android:textColor="#E6FFFFFF"
        android:textSize="14sp"
        android:textStyle="bold" />
</LinearLayout>
"""

private const val COMPACT_WIDGET_INFO_XML = """<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:initialLayout="@layout/clue_compact_widget"
    android:minHeight="40dp"
    android:minResizeHeight="40dp"
    android:minResizeWidth="110dp"
    android:minWidth="180dp"
    android:resizeMode="horizontal|vertical"
    android:targetCellHeight="1"
    android:targetCellWidth="3"
    android:updatePeriodMillis="1800000"
    android:widgetCategory="home_screen" />
"""

private const val DISCREET_WIDGET_INFO_XML = """<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:initialLayout="@layout/clue_discreet_widget"
    android:minHeight="40dp"
    android:minResizeHeight="40dp"
    android:minResizeWidth="110dp"
    android:minWidth="110dp"
    android:resizeMode="horizontal|vertical"
    android:targetCellHeight="1"
    android:targetCellWidth="2"
    android:updatePeriodMillis="1800000"
    android:widgetCategory="home_screen" />
"""

/**
 * Adds two custom home-screen widgets (Clue Compact Countdown + Symptom Predictions,
 * and Clue Discreet privacy pill) and unlocks flexible resizing on Clue's built-in widgets.
 */
@Suppress("unused")
val clueBetterWidgetsPatch = bytecodePatch(
    name = "Better widgets",
    description = "Adds Clue Compact (cycle countdown + symptom predictions) and Clue Discreet (privacy pill) widgets, and unlocks full resizing on built-in widgets.",
    default = false,
) {
    compatibleWith(CLUE_COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    dependsOn(
        resourcePatch {
            execute {
                // 1. Unlock flexible horizontal|vertical resizing on Clue's built-in widgets.
                listOf(
                    "res/xml/cycleview_app_widget_info.xml",
                    "res/xml/tracking_app_widget_info.xml",
                ).forEach { xmlPath ->
                    runCatching {
                        document(xmlPath).use { doc ->
                            val provider = doc.getElementsByTagName("appwidget-provider").item(0) as? Element
                                ?: return@use
                            provider.setAttribute("android:resizeMode", "horizontal|vertical")
                            provider.setAttribute("android:minResizeWidth", "110dp")
                            provider.setAttribute("android:minResizeHeight", "40dp")
                        }
                    }
                }

                // 2. Write custom widget drawable, layouts, and provider info XMLs.
                val resDir = this["res", false]
                mapOf(
                    "drawable/clue_better_widget_bg.xml" to WIDGET_BG_XML,
                    "layout/clue_compact_widget.xml" to COMPACT_WIDGET_LAYOUT_XML,
                    "layout/clue_discreet_widget.xml" to DISCREET_WIDGET_LAYOUT_XML,
                    "xml/clue_compact_widget_info.xml" to COMPACT_WIDGET_INFO_XML,
                    "xml/clue_discreet_widget_info.xml" to DISCREET_WIDGET_INFO_XML,
                ).forEach { (relPath, content) ->
                    val target = resDir.resolve(relPath)
                    target.parentFile?.mkdirs()
                    target.writeText(content)
                }

                // 3. Register both custom AppWidgetProvider receivers in AndroidManifest.xml.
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

        // Hook after all fields are initialized (right before return-void).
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
    }
}
