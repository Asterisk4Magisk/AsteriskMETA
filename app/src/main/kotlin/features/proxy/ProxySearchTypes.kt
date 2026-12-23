// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package features.proxy

/** Reuse the immutable search key across delay batches. Never retain the node snapshots themselves. */
internal class ProxySearchTypes<K, N>(private val type: (N) -> String) {
    private var types = emptyMap<K, String>()

    fun snapshot(nodes: Map<K, N>): Map<K, String> {
        if (types.size != nodes.size || nodes.any { [id, node] -> types[id] != type(node) }) {
            types = nodes.mapValues { [_, node] -> type(node) }
        }
        return types
    }
}
