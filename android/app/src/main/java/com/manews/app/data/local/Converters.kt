package com.manews.app.data.local

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class Converters {
    private val gson = Gson()

    @TypeConverter
    fun fromStringList(value: List<String>?): String {
        return gson.toJson(value ?: emptyList<String>())
    }

    @TypeConverter
    fun toStringList(value: String?): List<String> {
        if (value.isNullOrEmpty()) return emptyList()
        val listType = object : TypeToken<List<String>>() {}.type
        return gson.fromJson(value, listType)
    }

    @TypeConverter
    fun fromRelatedSourceList(value: List<RelatedSourceItem>?): String {
        return gson.toJson(value ?: emptyList<RelatedSourceItem>())
    }

    @TypeConverter
    fun toRelatedSourceList(value: String?): List<RelatedSourceItem> {
        if (value.isNullOrEmpty()) return emptyList()
        val listType = object : TypeToken<List<RelatedSourceItem>>() {}.type
        return gson.fromJson(value, listType)
    }

    @TypeConverter
    fun fromRelatedArticleList(value: List<RelatedArticleItem>?): String {
        return gson.toJson(value ?: emptyList<RelatedArticleItem>())
    }

    @TypeConverter
    fun toRelatedArticleList(value: String?): List<RelatedArticleItem> {
        if (value.isNullOrEmpty()) return emptyList()
        val listType = object : TypeToken<List<RelatedArticleItem>>() {}.type
        return gson.fromJson(value, listType)
    }
}
