package com.pacesprint.run.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pacesprint.run.model.AppPersistedState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "pacesprint_prefs")

class PlanRepository(private val context: Context) {

    private val stateKey = stringPreferencesKey("app_state_json_v1")

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val stateFlow: Flow<AppPersistedState> = context.dataStore.data.map { prefs ->
        val raw = prefs[stateKey]
        if (raw.isNullOrBlank()) {
            defaultInitialState()
        } else {
            runCatching { json.decodeFromString<AppPersistedState>(raw) }
                .getOrElse { defaultInitialState() }
                .let { state ->
                    if (state.plans.isEmpty()) defaultInitialState() else state
                }
        }
    }

    suspend fun saveState(state: AppPersistedState) {
        val serialized = json.encodeToString(state)
        context.dataStore.edit { prefs ->
            prefs[stateKey] = serialized
        }
    }

    suspend fun updateState(transform: (AppPersistedState) -> AppPersistedState) {
        context.dataStore.edit { prefs ->
            val raw = prefs[stateKey]
            val current = if (raw.isNullOrBlank()) {
                defaultInitialState()
            } else {
                runCatching { json.decodeFromString<AppPersistedState>(raw) }
                    .getOrElse { defaultInitialState() }
                    .let { if (it.plans.isEmpty()) defaultInitialState() else it }
            }
            val updated = transform(current)
            prefs[stateKey] = json.encodeToString(updated)
        }
    }

    fun exportPlanJson(state: AppPersistedState): String {
        val active = state.plans.firstOrNull { it.id == state.activePlanId }
            ?: state.plans.firstOrNull()
            ?: DefaultPlans.createProvincialExam1000mPlan()
        return json.encodeToString(active)
    }

    private fun defaultInitialState(): AppPersistedState {
        val defaultPlan = DefaultPlans.createProvincialExam1000mPlan()
        return AppPersistedState(
            plans = listOf(defaultPlan),
            activePlanId = defaultPlan.id,
            selectedPhaseIndex = 0,
            logs = emptyList(),
            voiceEnabled = true,
            metronomeEnabled = false,
            metronomeBpm = 178
        )
    }
}
