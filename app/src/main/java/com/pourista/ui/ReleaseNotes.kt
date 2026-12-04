package com.pourista.ui

import androidx.annotation.StringRes
import com.pourista.R

/**
 * The change history for the "What is new" dialog. The freshest version on top.
 *
 * The list is kept by hand together with `CHANGELOG.md`: the file holds the details for those who
 * read the repository, here is the same thing briefly and in the language of the app.
 */
object ReleaseNotes {

    data class Release(val version: String, @param:StringRes val body: Int)

    val all: List<Release> = listOf(
        Release("2.0.1", R.string.notes_2_0_1),
        Release("2.0", R.string.notes_2_0),
        Release("1.9.8", R.string.notes_1_9_8),
        Release("1.9.7", R.string.notes_1_9_7),
        Release("1.9.6", R.string.notes_1_9_6),
        Release("1.9.5", R.string.notes_1_9_5),
        Release("1.9.4", R.string.notes_1_9_4),
        Release("1.9.3", R.string.notes_1_9_3),
        Release("1.9.2", R.string.notes_1_9_2),
        Release("1.9.1", R.string.notes_1_9_1),
        Release("1.9.0", R.string.notes_1_9_0),
        Release("1.8.2", R.string.notes_1_8_2),
        Release("1.8.1", R.string.notes_1_8_1),
        Release("1.8.0", R.string.notes_1_8_0),
        Release("1.7.2", R.string.notes_1_7_2),
        Release("1.7.1", R.string.notes_1_7_1),
        Release("1.7.0", R.string.notes_1_7_0),
        Release("1.6.1", R.string.notes_1_6_1),
        Release("1.6.0", R.string.notes_1_6_0),
        Release("1.5.0", R.string.notes_1_5_0),
        Release("1.4.0", R.string.notes_1_4_0),
        Release("1.3.0", R.string.notes_1_3_0),
        Release("1.2.0", R.string.notes_1_2_0),
        Release("1.1.0", R.string.notes_1_1_0),
        Release("1.0.0", R.string.notes_1_0_0),
    )
}
