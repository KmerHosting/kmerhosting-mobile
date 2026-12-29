package com.kmerhosting.shared

/** Public values made for client applications. No secret belongs here. */
object Config {
    const val SUPABASE_URL = "https://igihzeyfgwhnuiflamvn.supabase.co"
    const val SUPABASE_KEY = "sb_publishable_DA_Z7P8cQ0CNAA26nekJTg_Tm0LLaO8"
    const val DASH_URL = "https://dash.kmerhosting.com"
    const val VPS_URL = "https://lxc.kmerhosting.com"
    const val SITE_URL = "https://kmerhosting.com"
    const val TERMS_URL = "$SITE_URL/terms"
    const val PRIVACY_URL = "$SITE_URL/privacy"
    const val SUPPORT_EMAIL = "support@kmerhosting.com"
    const val TURNSTILE_SITE_KEY = "0x4AAAAAAFAUaDQvnWWmZ0E1"
    const val GOOGLE_WEB_CLIENT_ID = "97894376606-2ccjn5ucf8l92ba0b7kpl9n95rlh3fg8.apps.googleusercontent.com"

    /** Google's own account window. Off until the application is registered with Google: the browser is used instead. */
    const val GOOGLE_WINDOW = false

    /** Return address of a sign-in made in the browser (Google, GitHub), accepted by Supabase Auth. */
    const val OAUTH_REDIRECT = "kmerhosting://auth/callback"
}
