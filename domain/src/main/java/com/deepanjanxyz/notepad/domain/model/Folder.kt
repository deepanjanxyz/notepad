package com.deepanjanxyz.notepad.domain.model

/**
 * Shared folder model supporting nested folders (folders inside folders)
 * and supported note color indices across Android, Windows, Linux, and macOS.
 */
data class Folder(
    val id: Long = 0L,
    val name: String,
    val parentFolderId: Long? = null,
    val colorIndex: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

object FolderTree {

    fun childrenOf(folders: List<Folder>, parentId: Long?): List<Folder> =
        folders
            .filter { it.parentFolderId == parentId }
            .sortedBy { it.name.lowercase() }

    fun breadcrumb(folders: List<Folder>, folderId: Long?): List<Folder> {
        if (folderId == null) return emptyList()
        val byId = folders.associateBy { it.id }
        val result = mutableListOf<Folder>()
        val visited = mutableSetOf<Long>()
        var current = byId[folderId]
        while (current != null && visited.add(current.id)) {
            result.add(current)
            current = current.parentFolderId?.let { byId[it] }
        }
        return result.reversed()
    }

    fun descendantIds(folders: List<Folder>, folderId: Long): Set<Long> {
        val result = mutableSetOf<Long>()
        val queue = ArrayDeque<Long>()
        queue.add(folderId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (child in folders) {
                if (child.parentFolderId == current && result.add(child.id)) {
                    queue.add(child.id)
                }
            }
        }
        return result
    }

    fun canMoveInto(folders: List<Folder>, folderId: Long, targetParentId: Long?): Boolean {
        if (targetParentId == null) return true
        if (targetParentId == folderId) return false
        return targetParentId !in descendantIds(folders, folderId)
    }

    fun flattenedTree(
        folders: List<Folder>,
        parentId: Long? = null,
        depth: Int = 0,
        visited: MutableSet<Long> = mutableSetOf()
    ): List<Pair<Folder, Int>> {
        val out = mutableListOf<Pair<Folder, Int>>()
        for (folder in childrenOf(folders, parentId)) {
            if (!visited.add(folder.id)) continue
            out.add(folder to depth)
            out.addAll(flattenedTree(folders, folder.id, depth + 1, visited))
        }
        return out
    }
}
