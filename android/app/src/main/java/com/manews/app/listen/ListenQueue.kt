package com.manews.app.listen

/** The articles to be read one after another, and which one is being read. */
data class ListenQueue(val ids: List<String>, val index: Int) {
    val current: String get() = ids[index]
    val hasNext: Boolean get() = index < ids.lastIndex
    val hasPrevious: Boolean get() = index > 0

    fun next(): ListenQueue = if (hasNext) copy(index = index + 1) else this
    fun previous(): ListenQueue = if (hasPrevious) copy(index = index - 1) else this

    companion object {
        /**
         * Starts at [articleId] within [browsing], the list the reader was looking at. An article that is not
         * in it (opened from "related") is read first, then the list from its top.
         */
        fun of(articleId: String, browsing: List<String>): ListenQueue {
            val list = browsing.distinct()
            val index = list.indexOf(articleId)
            return if (index >= 0) ListenQueue(list, index) else ListenQueue(listOf(articleId) + list, 0)
        }
    }
}
