package com.tambal_ban.core.utils

import com.tambal_ban.BuildConfig

object SupabaseConfig {
    const val URL = "${BuildConfig.SUPABASE_URL}/"
    const val ANON_KEY = BuildConfig.SUPABASE_ANON_KEY
    const val STORAGE_PUBLIC_URL = "${BuildConfig.SUPABASE_URL}/storage/v1/object/public"
}
