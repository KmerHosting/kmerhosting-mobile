package com.kmerhosting.shared.vps

// The same rules as the servers', to answer before sending.

private const val SYMBOLS = "!@#$^&*?_~"
private val lxcSnapshot = Regex("[a-z0-9][a-z0-9-]{0,47}")
private val kvmSnapshot = Regex("[A-Za-z0-9 -]{1,30}")

fun acceptsPassword(kind: VpsKind, password: String): Boolean = when (kind) {
    VpsKind.Lxc -> password.length in 10..128 && password.none { it == '\n' || it == '\r' }
    VpsKind.Kvm -> {
        val digits = password.count { it in '0'..'9' }
        val symbols = password.count { it in SYMBOLS }
        password.length >= 8 && password.any { it in 'a'..'z' } && password.any { it in 'A'..'Z' } && ((digits >= 1 && symbols >= 2) || (digits >= 3 && symbols >= 1))
    }
}

fun acceptsSnapshotName(kind: VpsKind, name: String): Boolean = (if (kind == VpsKind.Lxc) lxcSnapshot else kvmSnapshot).matches(name) && name.isNotBlank()
