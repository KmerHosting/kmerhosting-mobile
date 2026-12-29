package com.kmerhosting.shared.services

import com.kmerhosting.shared.account.Service
import com.kmerhosting.shared.account.StatusGroup

/** Filter by type, at the top of the list. */
enum class ServiceType {
    All, Vps, Hosting, Domains, Email;

    fun holds(kind: Service.Kind): Boolean = when (this) {
        All -> true
        Vps -> kind == Service.Kind.Lxc || kind == Service.Kind.Kvm
        Hosting -> kind == Service.Kind.Hosting || kind == Service.Kind.Reseller
        Domains -> kind == Service.Kind.Domain
        Email -> kind == Service.Kind.Email
    }

    companion object {
        /** From an address or another screen ("domains"). */
        fun of(name: String?): ServiceType = entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: All
    }
}

enum class ServiceSort { NextDate, Name, Type }

data class ServiceFilter(
    val type: ServiceType = ServiceType.All,
    val query: String = "",
    val sort: ServiceSort = ServiceSort.NextDate,
    val groups: Set<StatusGroup> = usual,
) {
    companion object {
        /** Services that have ended are hidden until they are asked for. */
        val usual: Set<StatusGroup> = StatusGroup.entries.toSet() - StatusGroup.Ended
    }
}

fun List<ServiceLine>.select(filter: ServiceFilter): List<ServiceLine> {
    val query = filter.query.trim()
    // A search looks everywhere, unless the customer chose the states themselves.
    val groups = if (query.isNotEmpty() && filter.groups == ServiceFilter.usual) StatusGroup.entries.toSet() else filter.groups
    return filter { filter.type.holds(it.service.kind) && it.state.group in groups && it.service.matches(query) }.sortedWith(order(filter.sort))
}

private fun Service.matches(query: String): Boolean = query.isEmpty() || listOf(title, plan.orEmpty(), category).any { it.contains(query, ignoreCase = true) }

private fun order(sort: ServiceSort): Comparator<ServiceLine> {
    val name = compareBy<ServiceLine> { it.service.title.lowercase() }
    return when (sort) {
        ServiceSort.NextDate -> compareBy<ServiceLine>({ it.ended }, { it.date ?: Long.MAX_VALUE }).then(name)
        ServiceSort.Name -> name.thenBy { it.service.kind }
        ServiceSort.Type -> compareBy<ServiceLine> { it.service.kind }.then(name)
    }
}
