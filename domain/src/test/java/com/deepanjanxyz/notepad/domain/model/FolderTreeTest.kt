package com.deepanjanxyz.notepad.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderTreeTest {

    private val sample = listOf(
        Folder(id = 1, name = "Work", parentFolderId = null, colorIndex = 1),
        Folder(id = 2, name = "Projects", parentFolderId = 1, colorIndex = 2),
        Folder(id = 3, name = "Mobile", parentFolderId = 2, colorIndex = 3),
        Folder(id = 4, name = "Personal", parentFolderId = null, colorIndex = 4)
    )

    @Test
    fun breadcrumbBuildsFullNestedPath() {
        val path = FolderTree.breadcrumb(sample, 3).map { it.name }
        assertEquals(listOf("Work", "Projects", "Mobile"), path)
    }

    @Test
    fun preventsCircularFolderNesting() {
        assertFalse(FolderTree.canMoveInto(sample, 1, 1))
        assertFalse(FolderTree.canMoveInto(sample, 1, 3))
        assertTrue(FolderTree.canMoveInto(sample, 2, 4))
        assertTrue(FolderTree.canMoveInto(sample, 2, null))
    }

    @Test
    fun flattenedTreeRespectsHierarchyDepth() {
        val flat = FolderTree.flattenedTree(sample).map { it.first.name to it.second }
        assertEquals(
            listOf("Personal" to 0, "Work" to 0, "Projects" to 1, "Mobile" to 2),
            flat
        )
    }
}
