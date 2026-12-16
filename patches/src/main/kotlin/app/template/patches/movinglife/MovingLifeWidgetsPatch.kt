package app.template.patches.movinglife

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.template.patches.shared.Constants.MOVINGLIFE_COMPATIBILITY
import org.w3c.dom.Element

private const val ML_WIDGET_BRIDGE = "Lapp/template/extension/MovingLifeWidgetBridge;"

private val MovingLifeMainActivityOnCreateFingerprint = Fingerprint(
    definingClass = "Lcom/moving/movinglife/MainActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private fun buildCardShapeXml(solid: String, stroke: String) = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="$solid" />
    <corners android:radius="22dp" />
    <stroke android:width="1dp" android:color="$stroke" />
</shape>
"""

private const val PREVIEW_SPARKLINE_XML = """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="260dp"
    android:height="36dp"
    android:viewportWidth="260"
    android:viewportHeight="36">
    <path
        android:pathData="M10,22 L52,18 L94,24 L136,15 L178,19 L220,12 L250,10"
        android:strokeWidth="2.5"
        android:strokeLineCap="round"
        android:strokeLineJoin="round"
        android:strokeColor="#452B2B28" />
    <path
        android:pathData="M10,22 L52,20 L94,21 L136,18 L178,17 L220,14 L250,12"
        android:strokeWidth="3.5"
        android:strokeLineCap="round"
        android:strokeLineJoin="round"
        android:strokeColor="#FF1C7898" />
    <path
        android:fillColor="#FF2B2B28"
        android:pathData="M250,12 m-4,0 a4,4 0 1,0 8,0 a4,4 0 1,0 -8,0" />
</vector>
"""

private fun buildWeightWidgetLayoutXml(preview: Boolean): String {
    val weightText = if (preview) "68.4 kg" else "--.- kg"
    val deltaText = if (preview) "-0.3 kg" else ""
    val deltaVis = if (preview) "visible" else "gone"
    val dateText = if (preview) "Today" else "MovingLife"
    val metricsText = if (preview) "Fat 16.2% · Muscle 52.1% · 1640 kcal" else "Weigh in once to sync"
    val chartSrc = if (preview) """
            android:src="@drawable/ml_preview_sparkline"""" else ""

    return """<?xml version="1.0" encoding="utf-8"?>
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/ml_widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent">

    <ImageView
        android:id="@+id/ml_widget_bg"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:contentDescription=""
        android:scaleType="fitXY"
        android:src="@drawable/ml_bg_light" />

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:orientation="vertical"
        android:paddingLeft="16dp"
        android:paddingTop="12dp"
        android:paddingRight="16dp"
        android:paddingBottom="12dp">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:gravity="center_vertical"
            android:orientation="horizontal">

            <TextView
                android:id="@+id/ml_widget_weight"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:includeFontPadding="false"
                android:maxLines="1"
                android:text="$weightText"
                android:textColor="#FF2B2B28"
                android:textSize="21sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/ml_widget_delta"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginLeft="10dp"
                android:includeFontPadding="false"
                android:maxLines="1"
                android:text="$deltaText"
                android:textColor="#FF1C7898"
                android:textSize="13sp"
                android:textStyle="bold"
                android:visibility="$deltaVis" />

            <TextView
                android:id="@+id/ml_widget_date"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:ellipsize="end"
                android:gravity="right"
                android:includeFontPadding="false"
                android:maxLines="1"
                android:text="$dateText"
                android:textColor="#FF6E6A65"
                android:textSize="12sp" />
        </LinearLayout>

        <TextView
            android:id="@+id/ml_widget_metrics"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="4dp"
            android:ellipsize="end"
            android:includeFontPadding="false"
            android:maxLines="1"
            android:text="$metricsText"
            android:textColor="#FF6E6A65"
            android:textSize="12sp" />

        <ImageView
            android:id="@+id/ml_widget_chart"
            android:layout_width="match_parent"
            android:layout_height="0dp"
            android:layout_marginTop="6dp"
            android:layout_weight="1"
            android:contentDescription="Weight trend"
            android:scaleType="fitCenter"$chartSrc />
    </LinearLayout>
</FrameLayout>
"""
}

private const val WEIGHT_WIDGET_INFO_XML = """<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:initialLayout="@layout/ml_weight_widget"
    android:minHeight="100dp"
    android:minResizeHeight="76dp"
    android:minResizeWidth="200dp"
    android:minWidth="300dp"
    android:previewLayout="@layout/ml_weight_widget_preview"
    android:resizeMode="horizontal|vertical"
    android:targetCellHeight="2"
    android:targetCellWidth="5"
    android:updatePeriodMillis="1800000"
    android:widgetCategory="home_screen" />
"""

/**
 * Adds a full-width home-screen Weight & 7-day EMA Trend widget to MovingLife
 * (Auto Day/Night styling, live picker preview, and resize-aware sparkline).
 */
@Suppress("unused")
val movingLifeWidgetsPatch = bytecodePatch(
    name = "Weight & trend widget",
    description = "Adds a full-width MovingLife home-screen widget showing latest weight, body fat, muscle, BMR, and a 7-day EMA trend sparkline.",
    default = true,
) {
    compatibleWith(MOVINGLIFE_COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    dependsOn(
        resourcePatch {
            execute {
                val resDir = this["res", false]
                mapOf(
                    "drawable/ml_bg_light.xml" to buildCardShapeXml("#FFFCFCF8", "#FFE6E4DE"),
                    "drawable/ml_bg_dark.xml" to buildCardShapeXml("#F21B1B20", "#26FFFFFF"),
                    "drawable/ml_preview_sparkline.xml" to PREVIEW_SPARKLINE_XML,
                    "layout/ml_weight_widget.xml" to buildWeightWidgetLayoutXml(preview = false),
                    "layout/ml_weight_widget_preview.xml" to buildWeightWidgetLayoutXml(preview = true),
                    "xml/ml_weight_widget_info.xml" to WEIGHT_WIDGET_INFO_XML,
                ).forEach { (relPath, content) ->
                    val target = resDir.resolve(relPath)
                    target.parentFile?.mkdirs()
                    target.writeText(content)
                }

                document("AndroidManifest.xml").use { doc ->
                    val appNode = doc.getElementsByTagName("application").item(0) as? Element ?: return@use
                    val receiverName = "app.template.extension.MovingLifeWeightWidgetProvider"
                    val existing = doc.getElementsByTagName("receiver")
                    val alreadyAdded = (0 until existing.length).any { i ->
                        (existing.item(i) as? Element)?.getAttribute("android:name") == receiverName
                    }
                    if (!alreadyAdded) {
                        val receiver = doc.createElement("receiver")
                        receiver.setAttribute("android:name", receiverName)
                        receiver.setAttribute("android:exported", "true")
                        receiver.setAttribute("android:label", "MovingLife Weight")

                        val filter = doc.createElement("intent-filter")
                        val action = doc.createElement("action")
                        action.setAttribute("android:name", "android.appwidget.action.APPWIDGET_UPDATE")
                        filter.appendChild(action)
                        receiver.appendChild(filter)

                        val meta = doc.createElement("meta-data")
                        meta.setAttribute("android:name", "android.appwidget.provider")
                        meta.setAttribute("android:resource", "@xml/ml_weight_widget_info")
                        receiver.appendChild(meta)

                        appNode.appendChild(receiver)
                    }
                }
            }
        },
    )

    execute {
        MovingLifeMainActivityOnCreateFingerprint.methodOrNull?.addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $ML_WIDGET_BRIDGE->init(Landroid/content/Context;)V",
        )
    }
}
