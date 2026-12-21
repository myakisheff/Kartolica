package com.kartolika.app.domain.repository

interface SyncRepository {

    /**
     * push отложенных операций из sync_queue в Supabase, затем pull изменений.
     * Возвращает true, если удалось полностью синхронизироваться.
     */
    suspend fun syncNow(): Boolean
}
