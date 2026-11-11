package com.arslan.customanimator.notify.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arslan.customanimator.notify.data.IgnoreManager
import com.arslan.customanimator.notify.data.IgnoreRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class IgnoredNotificationsViewModel(application: Application) : AndroidViewModel(application) {

    private val ignoreManager = IgnoreManager(application)

    private val _rules = MutableStateFlow<List<IgnoreRule>>(emptyList())
    val rules: StateFlow<List<IgnoreRule>> = _rules.asStateFlow()

    init {
        refresh()
    }

    fun saveRule(rule: IgnoreRule) = update { ignoreManager.saveRule(rule) }

    fun removeRule(id: String) = update { ignoreManager.removeRule(id) }

    fun refresh() = update {}

    private fun update(change: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            change()
            val updated = ignoreManager.getRules()
            withContext(Dispatchers.Main) { _rules.value = updated }
        }
    }
}
