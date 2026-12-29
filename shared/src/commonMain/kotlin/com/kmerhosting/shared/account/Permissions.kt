package com.kmerhosting.shared.account

/** What a person may do on somebody else's account. On one's own account everything is allowed. */
enum class Permission(val key: String) {
    ViewServices("services.view"),
    ManageServices("services.manage"),
    AccessServices("services.access"),
    DeleteServices("services.delete"),
    ViewBilling("billing.view"),
    Spend("billing.spend"),
    Support("support"),
    ManageTeam("team.manage"),
}
