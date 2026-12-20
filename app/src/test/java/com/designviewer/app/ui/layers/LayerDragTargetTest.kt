package com.designviewer.app.ui.layers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LayerDragTargetTest {

    private fun leafItem(key: String, id: Int, depth: Int = 0) = PanelLayerItem(
        key = key,
        name = key,
        depth = depth,
        isFolder = false,
        memberIds = setOf(id),
        leafId = id,
        eyeState = LayerEyeState.ON,
        isEffectivelyVisible = true
    )

    private fun folderItem(key: String, memberIds: Set<Int>, depth: Int = 0) = PanelLayerItem(
        key = key,
        name = key,
        depth = depth,
        isFolder = true,
        isExpanded = true,
        memberIds = memberIds,
        leafId = null,
        eyeState = LayerEyeState.ON,
        isEffectivelyVisible = true
    )

    @Test
    fun draggingOverUpperAndLowerHalfOfNeighborSelectsBeforeAndAfter() {
        val a = leafItem("a", 1)
        val b = leafItem("b", 2)
        val c = leafItem("c", 3)
        val itemsByKey = mapOf(a.key to a, b.key to b, c.key to c)
        val slots = listOf(
            VisibleLayerSlot("a", 0f, 100f),
            VisibleLayerSlot("b", 100f, 200f),
            VisibleLayerSlot("c", 200f, 300f)
        )

        // Staying inside own slot returns null (no accidental reorder)
        assertNull(computeLayerDropTarget("a", a.memberIds, 50f, itemsByKey, slots))

        // Upper half of "b" -> place before "b"
        assertEquals(
            LayerDropTarget("b", placeAfter = false),
            computeLayerDropTarget("a", a.memberIds, 120f, itemsByKey, slots)
        )

        // Lower half of "b" -> place after "b"
        assertEquals(
            LayerDropTarget("b", placeAfter = true),
            computeLayerDropTarget("a", a.memberIds, 180f, itemsByKey, slots)
        )

        // Lower half of "c" -> place after "c"
        assertEquals(
            LayerDropTarget("c", placeAfter = true),
            computeLayerDropTarget("a", a.memberIds, 275f, itemsByKey, slots)
        )
    }

    @Test
    fun draggingFolderSkipsOwnDescendantsToPreventCycles() {
        val folder = folderItem("folder_1", setOf(10, 11, 12))
        val child1 = leafItem("child_1", 11, depth = 1)
        val child2 = leafItem("child_2", 12, depth = 1)
        val siblingBelow = leafItem("sibling", 20, depth = 0)
        val itemsByKey = mapOf(
            folder.key to folder,
            child1.key to child1,
            child2.key to child2,
            siblingBelow.key to siblingBelow
        )
        val slots = listOf(
            VisibleLayerSlot("folder_1", 0f, 100f),
            VisibleLayerSlot("child_1", 100f, 200f),
            VisibleLayerSlot("child_2", 200f, 300f),
            VisibleLayerSlot("sibling", 300f, 400f)
        )

        // Dragging folder past its own children never targets child_1 or child_2
        val overChildren = computeLayerDropTarget("folder_1", folder.memberIds, 250f, itemsByKey, slots)
        assertEquals(LayerDropTarget("sibling", placeAfter = false), overChildren)

        // Dragging to lower half of sibling below places folder after sibling
        val belowSibling = computeLayerDropTarget("folder_1", folder.memberIds, 380f, itemsByKey, slots)
        assertEquals(LayerDropTarget("sibling", placeAfter = true), belowSibling)
    }

    @Test
    fun draggingPastTopAndBottomEdgesSnapsCleanly() {
        val a = leafItem("a", 1)
        val b = leafItem("b", 2)
        val c = leafItem("c", 3)
        val itemsByKey = mapOf(a.key to a, b.key to b, c.key to c)
        val slots = listOf(
            VisibleLayerSlot("a", 0f, 100f),
            VisibleLayerSlot("b", 100f, 200f),
            VisibleLayerSlot("c", 200f, 300f)
        )

        // Dragging "c" above the top edge snaps before "a"
        assertEquals(
            LayerDropTarget("a", placeAfter = false),
            computeLayerDropTarget("c", c.memberIds, -40f, itemsByKey, slots)
        )

        // Dragging "a" past the bottom edge snaps after "c"
        assertEquals(
            LayerDropTarget("c", placeAfter = true),
            computeLayerDropTarget("a", a.memberIds, 360f, itemsByKey, slots)
        )
    }
}
