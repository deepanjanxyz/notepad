package com.deepanjanxyz.notepad.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.deepanjanxyz.notepad.domain.model.Label

@Entity(tableName = "labels_table")
data class LabelEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "color")
    val color: Long? = null,

    @ColumnInfo(name = "description")
    val description: String? = null
) {
    fun toDomain(): Label = Label(
        id = id,
        name = name,
        color = color,
        description = description
    )

    companion object {
        fun fromDomain(label: Label): LabelEntity = LabelEntity(
            id = label.id,
            name = label.name,
            color = label.color,
            description = label.description
        )
    }
}
