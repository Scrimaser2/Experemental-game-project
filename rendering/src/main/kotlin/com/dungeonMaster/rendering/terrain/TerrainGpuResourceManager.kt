package com.dungeonMaster.rendering.terrain

/** Graphics-thread adapter. A failed upload must clean up any partially created native resource. */
fun interface TerrainGpuDevice<R : AutoCloseable> {
    fun upload(data: TerrainMeshData): R
}

data class TerrainGpuBudget(val maxResources: Int = 128, val maxEstimatedBytes: Long = 64L * 1024 * 1024) {
    init { require(maxResources > 0 && maxEstimatedBytes > 0L) }
}

enum class TerrainGpuAdmission { ADMITTED, DEFERRED, PERMANENTLY_INADMISSIBLE, FAILED }

interface TerrainGpuResourceAccess<R : AutoCloseable> : AutoCloseable {
    val residentCount: Int
    val reservedCount: Int
    val estimatedResidentBytes: Long
    val estimatedReservedBytes: Long
    val disposalCount: Long
    val lastDisposalFailure: Exception? get() = null
    fun get(key: TerrainMeshRequestKey): TerrainGpuResourceView<R>?
    fun snapshot(): List<TerrainGpuResourceView<R>>
    fun upload(key: TerrainMeshRequestKey, data: TerrainMeshData, replacing: TerrainMeshRequestKey? = null,
               evictable: (TerrainMeshRequestKey) -> Boolean = { false }): TerrainGpuAdmission
    fun retire(key: TerrainMeshRequestKey): Boolean
}

data class TerrainGpuResourceView<R : AutoCloseable>(
    val key: TerrainMeshRequestKey,
    val data: TerrainMeshData,
    val resource: R,
    val lastUseNanos: Long
)

/** Sole owner of resident GPU handles and pre-allocation reservations. All calls are graphics-thread confined. */
class TerrainGpuResourceManager<R : AutoCloseable>(
    private val device: TerrainGpuDevice<R>,
    private val budget: TerrainGpuBudget = TerrainGpuBudget(),
    private val assertGraphicsThread: () -> Unit = {}
) : TerrainGpuResourceAccess<R> {
    private data class Reservation(val id: Long, val key: TerrainMeshRequestKey, val bytes: Long)
    private val residents = LinkedHashMap<TerrainMeshRequestKey, TerrainGpuResourceView<R>>(16, .75f, true)
    private val reservations = LinkedHashMap<Long, Reservation>()
    private var nextReservation = 1L
    private var reservedBytes = 0L
    private var closed = false
    private var resourceCreationDisabled = false
    override var disposalCount: Long = 0L
        private set
    var lastUploadFailure: Exception? = null
        private set
    override var lastDisposalFailure: Exception? = null
        private set
    private var admissionDisposalFailed = false

    override val residentCount: Int get() = residents.size
    override val reservedCount: Int get() = reservations.size
    override val estimatedResidentBytes: Long get() = residents.values.sumOf { it.data.estimatedBytes }
    override val estimatedReservedBytes: Long get() = reservedBytes
    override fun get(key: TerrainMeshRequestKey): TerrainGpuResourceView<R>? = residents[key]
    override fun snapshot(): List<TerrainGpuResourceView<R>> = residents.values.toList()

    override fun upload(
        key: TerrainMeshRequestKey,
        data: TerrainMeshData,
        replacing: TerrainMeshRequestKey?,
        evictable: (TerrainMeshRequestKey) -> Boolean
    ): TerrainGpuAdmission {
        assertGraphicsThread()
        check(!closed) { "GPU resource manager is closed" }
        if (resourceCreationDisabled) return TerrainGpuAdmission.FAILED
        if (data.estimatedBytes > budget.maxEstimatedBytes) return TerrainGpuAdmission.PERMANENTLY_INADMISSIBLE
        if (key in residents) return TerrainGpuAdmission.ADMITTED
        admissionDisposalFailed = false
        val reservation = reserve(key, data.estimatedBytes, replacing, evictable)
            ?: return if (admissionDisposalFailed) TerrainGpuAdmission.FAILED else TerrainGpuAdmission.DEFERRED
        val candidate = try {
            device.upload(data)
        } catch (failure: Throwable) {
            release(reservation)
            if (failure is Exception) {
                lastUploadFailure = failure
                return TerrainGpuAdmission.FAILED
            }
            throw failure
        }
        release(reservation)
        try {
            residents[key] = TerrainGpuResourceView(key, data, candidate, System.nanoTime())
        } catch (failure: Throwable) {
            try { candidate.close() } catch (cleanupFailure: Throwable) { failure.addSuppressed(cleanupFailure) }
            if (failure is Exception) {
                lastUploadFailure = failure
                return TerrainGpuAdmission.FAILED
            }
            throw failure
        }
        val previous = replacing?.let(residents::remove)
        if (previous != null) dispose(previous.resource)
        return TerrainGpuAdmission.ADMITTED
    }

    override fun retire(key: TerrainMeshRequestKey): Boolean {
        assertGraphicsThread()
        val resident = residents.remove(key) ?: return false
        dispose(resident.resource)
        return true
    }

    private fun dispose(resource: R): Boolean {
        disposalCount++
        return try {
            resource.close()
            true
        } catch (failure: Exception) {
            lastDisposalFailure = failure
            resourceCreationDisabled = true
            false
        }
    }

    private fun reserve(
        key: TerrainMeshRequestKey,
        bytes: Long,
        replacing: TerrainMeshRequestKey?,
        evictable: (TerrainMeshRequestKey) -> Boolean
    ): Long? {
        val id = nextReservation++
        while (residents.size + reservations.size + 1 > budget.maxResources ||
            estimatedResidentBytes + reservedBytes + bytes > budget.maxEstimatedBytes) {
            val victim = residents.entries.firstOrNull { (residentKey, _) ->
                residentKey != replacing && evictable(residentKey)
            } ?: return null
            residents.remove(victim.key)
            if (!dispose(victim.value.resource)) {
                admissionDisposalFailed = true
                return null
            }
        }
        reservations[id] = Reservation(id, key, bytes)
        reservedBytes += bytes
        return id
    }

    private fun release(id: Long) {
        val reservation = reservations.remove(id) ?: return
        reservedBytes -= reservation.bytes
    }

    override fun close() {
        assertGraphicsThread()
        if (closed) return
        closed = true
        var firstFailure: Throwable? = null
        residents.values.forEach { view ->
            disposalCount++
            try { view.resource.close() } catch (failure: Throwable) {
                if (firstFailure == null) firstFailure = failure else firstFailure?.addSuppressed(failure)
            }
        }
        residents.clear()
        reservations.clear()
        reservedBytes = 0L
        firstFailure?.let { failure ->
            if (failure is Error) throw failure
            throw IllegalStateException("Failed to dispose terrain GPU resources", failure)
        }
    }
}
