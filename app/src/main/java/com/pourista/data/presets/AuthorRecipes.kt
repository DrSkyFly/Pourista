package com.pourista.data.presets

import android.content.Context
import android.content.res.Configuration
import com.pourista.R
import com.pourista.data.io.RecipeJson
import com.pourista.data.model.Recipe
import org.json.JSONObject
import java.util.Locale

object AuthorRecipes {
    fun all(context: Context): List<Recipe> {
        val config = Configuration(context.resources.configuration)
        // A secondary Russian system language must not localize an English or Ukrainian UI.
        config.setLocale(if (config.locales[0].language == "ru") Locale.forLanguageTag("ru") else Locale.ENGLISH)
        val resources = context.createConfigurationContext(config).resources
        val text = resources.openRawResource(R.raw.author_recipes).bufferedReader().use { it.readText() }
        return decode(text)
    }

    internal fun decode(text: String): List<Recipe> {
        val entries = JSONObject(text).getJSONArray("recipes")
        val keys = mutableSetOf<String>()
        return List(entries.length()) { index ->
            val entry = entries.getJSONObject(index)
            val key = entry.getString("authorKey")
            require(key.isNotBlank() && keys.add(key)) { "Author recipe keys must be nonempty and unique" }
            RecipeJson.decodeRecipe(entry).copy(authorKey = key, isBuiltIn = true, sortOrder = index)
        }
    }
}
