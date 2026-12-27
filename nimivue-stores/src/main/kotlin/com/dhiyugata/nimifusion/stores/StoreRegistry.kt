package com.dhiyugata.nimifusion.stores

import android.content.Context
import kotlinx.serialization.json.Json

interface StorePersistence { fun read(): String?; fun write(value: String): Boolean }
class StoreRegistry(private val persistence: StorePersistence) {
    private val json = Json
    @Synchronized fun stores(): List<SavedStore> = persistence.read()?.let { json.decodeFromString<List<SavedStore>>(it) }.orEmpty()
    @Synchronized fun add(preview: StorePreview): SavedStore {
        val current = stores()
        demand(current.size < 50 && current.none { it.indexUrl == preview.indexUrl }, StoreError.STALE_SELECTION)
        return preview.enroll().also { save(current + it) }
    }
    @Synchronized fun remove(store: SavedStore) { requireCurrent(store); save(stores().filterNot { it.indexUrl == store.indexUrl }) }
    @Synchronized fun requireCurrent(store: SavedStore) {
        demand(stores().singleOrNull { it.indexUrl == store.indexUrl } == store, StoreError.STORE_REMOVED)
    }
    private fun save(stores: List<SavedStore>) { check(persistence.write(json.encodeToString(stores))) }
    companion object {
        fun android(context: Context): StoreRegistry {
            val prefs = context.getSharedPreferences("nimivue_stores_v1", Context.MODE_PRIVATE)
            return StoreRegistry(object : StorePersistence {
                override fun read() = prefs.getString("stores", null)
                override fun write(value: String) = prefs.edit().putString("stores", value).commit()
            })
        }
    }
}
