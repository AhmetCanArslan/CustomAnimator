package com.arslan.customanimator.notify.data

import android.content.Context
import com.arslan.customanimator.utils.ParsedPref
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class IgnoreManager(context: Context) {

    private val prefs = context.getSharedPreferences("prime_notify_ignore", Context.MODE_PRIVATE)
    private val KEY = "ignore_rules"

    fun getRules(): List<IgnoreRule> = ruleSet().all

    fun rulesFor(packageName: String): List<IgnoreRule> = ruleSet().byPackage[packageName].orEmpty()

    private fun ruleSet(): RuleSet {
        val json = prefs.getString(KEY, null) ?: return RuleSet.EMPTY
        return parsedRules.get(json) {
            try {
                val type = object : TypeToken<List<IgnoreRule>>() {}.type
                RuleSet(gson.fromJson<List<IgnoreRule>>(it, type) ?: emptyList())
            } catch (e: Exception) {
                RuleSet.EMPTY
            }
        }
    }

    fun saveRule(rule: IgnoreRule) {
        val others = getRules().filterNot { it.id != rule.id && it.sameMatchAs(rule) }
        val exists = others.any { it.id == rule.id }
        save(if (exists) others.map { if (it.id == rule.id) rule else it } else others + rule)
    }

    fun removeRule(id: String) {
        save(getRules().filterNot { it.id == id })
    }

    private fun IgnoreRule.sameMatchAs(other: IgnoreRule): Boolean =
        type == other.type &&
            packageName == other.packageName &&
            matchValue == other.matchValue &&
            matchValue2 == other.matchValue2

    private fun save(rules: List<IgnoreRule>) {
        prefs.edit().putString(KEY, gson.toJson(rules)).apply()
    }

    private class RuleSet(val all: List<IgnoreRule>) {
        val byPackage: Map<String, List<IgnoreRule>> by lazy { all.groupBy { it.packageName } }

        companion object {
            val EMPTY = RuleSet(emptyList())
        }
    }

    private companion object {
        val gson = Gson()
        val parsedRules = ParsedPref<RuleSet>()
    }
}
