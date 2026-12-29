package com.kmerhosting.shared.vps

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VpsEntryRulesTest {
    @Test fun passwords() {
        assertTrue(acceptsPassword(VpsKind.Lxc, "0123456789"))
        assertFalse(acceptsPassword(VpsKind.Lxc, "012345678"))
        assertFalse(acceptsPassword(VpsKind.Lxc, "0123456789\n"))
        assertFalse(acceptsPassword(VpsKind.Lxc, "a".repeat(129)))
        assertTrue(acceptsPassword(VpsKind.Kvm, "Abcdef1!?"))
        assertTrue(acceptsPassword(VpsKind.Kvm, "Abcd123!"))
        assertFalse(acceptsPassword(VpsKind.Kvm, "Abcdef1!"))
        assertFalse(acceptsPassword(VpsKind.Kvm, "abcdef1!?"))
    }

    @Test fun snapshotNames() {
        assertTrue(acceptsSnapshotName(VpsKind.Lxc, "before-php-84"))
        assertFalse(acceptsSnapshotName(VpsKind.Lxc, "-before"))
        assertFalse(acceptsSnapshotName(VpsKind.Lxc, "Before"))
        assertFalse(acceptsSnapshotName(VpsKind.Lxc, "a".repeat(49)))
        assertTrue(acceptsSnapshotName(VpsKind.Kvm, "Before PHP 84"))
        assertFalse(acceptsSnapshotName(VpsKind.Kvm, " "))
    }
}
