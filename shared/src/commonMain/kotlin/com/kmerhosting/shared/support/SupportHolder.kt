package com.kmerhosting.shared.support

import com.kmerhosting.shared.Kmer

private var held: Pair<Kmer, SupportStore>? = null

/** One store for the whole app: the list, a conversation and the live updates share it. */
val Kmer.support: SupportStore
    get() {
        held?.let { (kmer, store) -> if (kmer === this) return store }
        return SupportStore(SupportApi(backend, http), cache, prefs, clock).also { held = this to it }
    }
