package app.template.patches.readera

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.template.patches.shared.Constants.READERA_COMPATIBILITY
import com.android.tools.smali.dexlib2.Opcode

private const val LIBRARY_RECYCLER = "Lorg/readera/library/RuriRecycler;"
private const val LIBRARY_ADAPTER = "Lja/o1;"
private const val RECYCLER_CLASS = "Landroidx/recyclerview/widget/RecyclerView;"
private const val SERIES_EXTENSION = "Lapp/template/extension/ReadEraSeriesDividers;"

@Suppress("unused")
val readEraLibrarySeriesDividersPatch = bytecodePatch(
    name = "Library series dividers",
    description = "Groups books by stored EPUB series metadata (calibre:series and EPUB3 belongs-to-collection), with a title-marker fallback, and draws a series header divider before each group.",
    default = true,
) {
    compatibleWith(READERA_COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    execute {
        var adapterHooks = 0
        var bindHooks = 0
        var recyclerHooks = 0
        var drawHooks = 0

        classDefForEach { classDef ->
            when (classDef.type) {
                LIBRARY_ADAPTER -> {
                    val mutable = mutableClassDefByOrNull(classDef.type) ?: return@classDefForEach
                    for (method in mutable.methods) {
                        if (method.name == "S" &&
                            method.returnType.toString() == "V" &&
                            method.parameterTypes.map { it.toString() } ==
                            listOf("Ljava/util/List;", "Ljava/util/List;")
                        ) {
                            val returns = mutableListOf<Int>()
                            var index = 0
                            for (instruction in method.implementation?.instructions ?: emptyList()) {
                                if (instruction.opcode == Opcode.RETURN_VOID) returns.add(index)
                                index++
                            }
                            for (returnIndex in returns.asReversed()) {
                                method.addInstruction(
                                    returnIndex,
                                    "invoke-static { p0 }, $SERIES_EXTENSION->groupFromAdapter(Ljava/lang/Object;)V",
                                )
                            }
                            adapterHooks += returns.size
                        }
                        if (method.name == "x" &&
                            method.returnType.toString() == "V" &&
                            method.parameterTypes.size == 2 &&
                            method.parameterTypes[1].toString() == "I"
                        ) {
                            val returns = mutableListOf<Int>()
                            var index = 0
                            for (instruction in method.implementation?.instructions ?: emptyList()) {
                                if (instruction.opcode == Opcode.RETURN_VOID) returns.add(index)
                                index++
                            }
                            for (returnIndex in returns.asReversed()) {
                                method.addInstruction(
                                    returnIndex,
                                    "invoke-static { p1, p2 }, $SERIES_EXTENSION->bind(Ljava/lang/Object;I)V",
                                )
                            }
                            bindHooks += returns.size
                        }
                    }
                }

                LIBRARY_RECYCLER -> {
                    val mutable = mutableClassDefByOrNull(classDef.type) ?: return@classDefForEach
                    for (method in mutable.methods) {
                        if (method.name != "setAdapter" ||
                            method.returnType.toString() != "V" ||
                            method.parameterTypes.map { it.toString() } !=
                            listOf("Landroidx/recyclerview/widget/RecyclerView\$h;")
                        ) {
                            continue
                        }
                        val returns = mutableListOf<Int>()
                        var index = 0
                        for (instruction in method.implementation?.instructions ?: emptyList()) {
                            if (instruction.opcode == Opcode.RETURN_VOID) returns.add(index)
                            index++
                        }
                        for (returnIndex in returns.asReversed()) {
                            method.addInstruction(
                                returnIndex,
                                "invoke-static { p0 }, $SERIES_EXTENSION->attach(Landroidx/recyclerview/widget/RecyclerView;)V",
                            )
                        }
                        recyclerHooks += returns.size
                    }
                }

                RECYCLER_CLASS -> {
                    val mutable = mutableClassDefByOrNull(classDef.type) ?: return@classDefForEach
                    for (method in mutable.methods) {
                        if (method.name != "onDraw" ||
                            method.returnType.toString() != "V" ||
                            method.parameterTypes.map { it.toString() } !=
                            listOf("Landroid/graphics/Canvas;")
                        ) {
                            continue
                        }
                        val returns = mutableListOf<Int>()
                        var index = 0
                        for (instruction in method.implementation?.instructions ?: emptyList()) {
                            if (instruction.opcode == Opcode.RETURN_VOID) returns.add(index)
                            index++
                        }
                        for (returnIndex in returns.asReversed()) {
                            method.addInstruction(
                                returnIndex,
                                "invoke-static { p1, p0 }, $SERIES_EXTENSION->draw(Landroid/graphics/Canvas;Landroidx/recyclerview/widget/RecyclerView;)V",
                            )
                        }
                        drawHooks += returns.size
                    }
                }
            }
        }

        println(
            "Library series dividers: adapter=$adapterHooks bind=$bindHooks " +
                "recycler=$recyclerHooks draw=$drawHooks"
        )
        if (adapterHooks == 0 || bindHooks == 0 || recyclerHooks == 0 || drawHooks == 0) {
            println("Library series dividers: WARNING - a hook target was not found; dividers may not appear")
        }
    }
}
