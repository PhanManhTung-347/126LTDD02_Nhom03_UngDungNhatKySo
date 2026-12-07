package com.example.nhom03_nhatkyso.data.local.room

import androidx.room.TypeConverter
import org.json.JSONArray

internal class RoomConverters {
    @TypeConverter fun encodePhotos(values: List<String>): String = JSONArray(values).toString()

    @TypeConverter fun decodePhotos(text: String): List<String> {
        val array = JSONArray(text)
        return List(array.length(), array::getString)
    }
}
