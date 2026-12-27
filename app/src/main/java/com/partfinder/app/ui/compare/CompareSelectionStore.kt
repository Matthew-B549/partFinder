package com.partfinder.app.ui.compare

import com.partfinder.app.data.local.dao.CompareDao
import com.partfinder.app.data.local.dao.ComponentCacheDao
import com.partfinder.app.data.local.entity.CachedComponentEntity
import com.partfinder.app.data.local.entity.CompareItemEntity
import com.partfinder.app.domain.model.Component
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Room-backed comparison selection tray (up to 4 parts) so selected parts
 * persist across app restarts and APK updates.
 */
class CompareSelectionStore(
    private val compareDao: CompareDao,
    private val componentCacheDao: ComponentCacheDao,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    companion object {
        const val MAX_COMPARE_ITEMS = 4
    }

    private val _selectedParts = MutableStateFlow<List<Component>>(emptyList())
    val selectedParts: StateFlow<List<Component>> = _selectedParts.asStateFlow()

    init {
        scope.launch {
            compareDao.observeCompareItems().collect { rows ->
                _selectedParts.value = rows
                    .mapNotNull { it.component?.toDomain() }
                    .take(MAX_COMPARE_ITEMS)
            }
        }
    }

    /**
     * Toggles [component] in the comparison list. Returns false if the tray is already full (4 parts).
     */
    fun toggle(component: Component): Boolean {
        var accepted = true
        var added = false
        _selectedParts.update { current ->
            val exists = current.any { it.mpn.equals(component.mpn, ignoreCase = true) }
            when {
                exists -> current.filterNot { it.mpn.equals(component.mpn, ignoreCase = true) }
                current.size >= MAX_COMPARE_ITEMS -> {
                    accepted = false
                    current
                }
                else -> {
                    added = true
                    current + component
                }
            }
        }

        if (accepted) {
            scope.launch {
                if (added) {
                    componentCacheDao.upsert(CachedComponentEntity.fromDomain(component))
                    compareDao.insert(CompareItemEntity(mpn = component.mpn))
                } else {
                    compareDao.deleteByMpn(component.mpn)
                }
            }
        }
        return accepted
    }

    fun remove(mpn: String) {
        _selectedParts.update { list -> list.filterNot { it.mpn.equals(mpn, ignoreCase = true) } }
        scope.launch {
            compareDao.deleteByMpn(mpn)
        }
    }

    fun clear() {
        _selectedParts.value = emptyList()
        scope.launch {
            compareDao.clearAll()
        }
    }

    fun isSelected(mpn: String): Boolean =
        _selectedParts.value.any { it.mpn.equals(mpn, ignoreCase = true) }
}
