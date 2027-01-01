package com.notchly.dynamicisland.core

/**
 * Menentukan aktivitas mana yang tampil. Murni Kotlin; dipanggil dari satu thread.
 * Aktivitas tidak pernah dibuang hanya karena kalah prioritas.
 */
class ActivityManager(private val onChange: (IslandState) -> Unit = {}) {
    private val items = LinkedHashMap<String, IslandActivity>()
    private var order: List<Kind> = Kind.entries
    private var selected: String? = null

    var state = IslandState()
        private set

    fun setPriority(custom: List<Kind>) {
        order = custom + Kind.entries.filterNot { it in custom }
        publish()
    }

    fun post(activity: IslandActivity) {
        val isNew = activity.id !in items
        items[activity.id] = activity
        val shown = state.current
        // Hal yang lebih mendesak atau peringatan baru membatalkan pilihan manual.
        if (isNew && shown != null && (activity.peek || rank(activity) < rank(shown))) selected = null
        publish()
    }

    fun remove(id: String) {
        if (items.remove(id) != null) publish()
    }

    fun removeKind(kind: Kind) {
        if (items.values.removeAll { it.kind == kind }) publish()
    }

    fun clear() {
        items.clear()
        publish()
    }

    fun get(id: String) = items[id]

    fun ofKind(kind: Kind) = items.values.filter { it.kind == kind }

    fun expire(now: Long) {
        if (items.values.removeAll { a -> a.expiresAt?.let { it <= now } == true }) publish()
    }

    fun expand() {
        if (state.current != null) emit(state.copy(expanded = true))
    }

    fun collapse() = emit(state.copy(expanded = false))

    /** Menampilkan aktivitas tertentu, misalnya saat titik atau kapsul kecilnya diketuk. */
    fun select(id: String) {
        if (id !in items) return
        selected = id
        publish()
    }

    fun next() = step(1)

    fun previous() = step(-1)

    private fun step(by: Int) {
        val list = sorted()
        if (list.size < 2) return
        val at = list.indexOfFirst { it.id == state.current?.id }
        selected = list[(at + by + list.size) % list.size].id
        publish()
    }

    private fun rank(a: IslandActivity) = order.indexOf(a.kind)

    /** Urutan: mendesak, lalu antrean peringatan sementara, lalu prioritas pengguna. */
    private fun sorted(): List<IslandActivity> {
        val newest = items.values.toList().asReversed()
        val urgent = newest.filter { it.kind.urgent }.sortedBy(::rank)
        // Peringatan sementara mengantre sesuai urutan datang, lalu tampil bergantian.
        // Peristiwa sistem (volume, senter, dll.) menjawab tindakan pengguna, jadi langsung di depan antrean.
        val events = newest.filter { !it.kind.urgent && it.peek && it.event != null }
        val peeks = events + items.values.filter { !it.kind.urgent && it.peek && it.event == null }
        val rest = items.values.filter { !it.kind.urgent && !it.peek }.sortedBy(::rank)
        return urgent + peeks + rest
    }

    private fun publish() {
        val list = sorted()
        val current = items[selected] ?: list.firstOrNull()
        if (items[selected] == null) selected = null
        emit(
            IslandState(
                current = current,
                others = list.filter { it.id != current?.id },
                total = list.size,
                expanded = state.expanded && current != null && current.id == state.current?.id,
                nextExpiry = list.mapNotNull { it.expiresAt }.minOrNull(),
            ),
        )
    }

    private fun emit(next: IslandState) {
        if (next == state) return
        state = next
        onChange(next)
    }
}
