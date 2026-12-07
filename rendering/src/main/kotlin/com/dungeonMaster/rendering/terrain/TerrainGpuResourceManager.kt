package com.dungeonMaster.rendering.terrain

/** Graphics-thread adapter. A failed upload must clean up any partially created native resource. */
fun interface TerrainGpuDevice<R : AutoCloseable> {
    fun upload(data: TerrainMeshData): R
}

data class TerrainGpuBudget(val maxResources: Int = 128, val maxEstimatedBytes: Long = 64L * 1024 * 1024) {
    init { require(maxResources > 0 && maxEstimatedBytes > 0L) }
}

enum class TerrainGpuAdmission {
    ADMITTED, DEFERRED, PERMANENTLY_INADMISSIBLE, FAILED,
    INVALID_MESH_DATA, PERMANENT_RESOURCE_FAILURE, INVALID_GRAPHICS_CONTEXT
}

enum class TerrainGpuFailureKind { INVALID_MESH_DATA, RECOVERABLE_UPLOAD, PERMANENT_RESOURCE, INVALID_GRAPHICS_CONTEXT }

class TerrainGpuUploadException(
    val kind: TerrainGpuFailureKind,
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)

interface TerrainGpuResourceAccess<R : AutoCloseable> : AutoCloseable {
    val residentCount: Int
    val reservedCount: Int
    val estimatedResidentBytes: Long
    val estimatedReservedBytes: Long
    val disposalCount: Long
    val lastUploadFailure: Exception? get() = null
    val lastDisposalFailure: Exception? get() = null
    fun get(key: TerrainMeshRequestKey): TerrainGpuResourceView<R>?
    fun snapshot(): List<TerrainGpuResourceView<R>>
    fun upload(key: TerrainMeshRequestKey, data: TerrainMeshData, replacing: TerrainMeshRequestKey? = null,
               evictable: (TerrainMeshRequestKey) -> Boolean = { false }): TerrainGpuAdmission
    fun retire(key: TerrainMeshRequestKey): Boolean
}

/** Small inventory seam for deterministic failure injection at the resident-publication boundary. */
interface TerrainGpuResidentStore<R : AutoCloseable> {
    val size: Int
    val estimatedBytes: Long
    fun get(key: TerrainMeshRequestKey): TerrainGpuResourceView<R>?
    fun put(view: TerrainGpuResourceView<R>)
    fun remove(key: TerrainMeshRequestKey): TerrainGpuResourceView<R>?
    fun firstEvictable(
        excludedKey: TerrainMeshRequestKey?,
        evictable: (TerrainMeshRequestKey) -> Boolean
    ): TerrainGpuResourceView<R>?
    fun snapshot(): List<TerrainGpuResourceView<R>>
    fun clear()
}

private class AccessOrderedTerrainGpuResidentStore<R : AutoCloseable> : TerrainGpuResidentStore<R> {
    private val values = LinkedHashMap<TerrainMeshRequestKey, TerrainGpuResourceView<R>>(16, .75f, true)
    override val size: Int get() = values.size
    override val estimatedBytes: Long get() = values.values.sumOf { it.data.estimatedBytes }
    override fun get(key: TerrainMeshRequestKey): TerrainGpuResourceView<R>? = values[key]
    override fun put(view: TerrainGpuResourceView<R>) { values[view.key] = view }
    override fun remove(key: TerrainMeshRequestKey): TerrainGpuResourceView<R>? = values.remove(key)
    override fun firstEvictable(
        excludedKey: TerrainMeshRequestKey?,
        evictable: (TerrainMeshRequestKey) -> Boolean
    ): TerrainGpuResourceView<R>? {
        for (resident in values.values) {
            if (resident.key != excludedKey && evictable(resident.key)) return resident
        }
        return null
    }
    override fun snapshot(): List<TerrainGpuResourceView<R>> = values.values.toList()
    override fun clear() = values.clear()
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
    private val assertGraphicsThread: () -> Unit = {},
    private val residents: TerrainGpuResidentStore<R> = AccessOrderedTerrainGpuResidentStore()
) : TerrainGpuResourceAccess<R> {
    private data class Reservation(val id: Long, val key: TerrainMeshRequestKey, val bytes: Long)
    private val reservations = LinkedHashMap<Long, Reservation>()
    private var nextReservation = 1L
    private var reservedBytes = 0L
    private var closed = false
    private var resourceCreationDisabled = false
    private var invalidGraphicsContext = false
    override var disposalCount: Long = 0L
        private set
    override var lastUploadFailure: Exception? = null
        private set
    override var lastDisposalFailure: Exception? = null
        private set
    private var admissionDisposalFailed = false

    override val residentCount: Int get() = residents.size
    override val reservedCount: Int get() = reservations.size
    override val estimatedResidentBytes: Long get() = residents.estimatedBytes
    override val estimatedReservedBytes: Long get() = reservedBytes
    override fun get(key: TerrainMeshRequestKey): TerrainGpuResourceView<R>? = residents.get(key)
    override fun snapshot(): List<TerrainGpuResourceView<R>> = residents.snapshot()

    override fun upload(
        key: TerrainMeshRequestKey,
        data: TerrainMeshData,
        replacing: TerrainMeshRequestKey?,
        evictable: (TerrainMeshRequestKey) -> Boolean
    ): TerrainGpuAdmission {
        assertGraphicsThread()
        check(!closed) { "GPU resource manager is closed" }
        disabledAdmission()?.let { return it }
        if (data.estimatedBytes > budget.maxEstimatedBytes) return TerrainGpuAdmission.PERMANENTLY_INADMISSIBLE
        if (residents.get(key) != null) return TerrainGpuAdmission.ADMITTED
        admissionDisposalFailed = false
        val reservation = reserve(key, data.estimatedBytes, replacing, evictable)
            ?: return reservationFailureAdmission()
        return uploadReservedCandidate(key, data, replacing, reservation)
    }

    private fun disabledAdmission(): TerrainGpuAdmission? = when {
        !resourceCreationDisabled -> null
        invalidGraphicsContext -> TerrainGpuAdmission.INVALID_GRAPHICS_CONTEXT
        else -> TerrainGpuAdmission.FAILED
    }

    private fun reservationFailureAdmission(): TerrainGpuAdmission =
        if (admissionDisposalFailed) TerrainGpuAdmission.FAILED else TerrainGpuAdmission.DEFERRED

    private fun uploadReservedCandidate(
        key: TerrainMeshRequestKey,
        data: TerrainMeshData,
        replacing: TerrainMeshRequestKey?,
        reservation: Long
    ): TerrainGpuAdmission {
        val candidate = try {
            device.upload(data)
        } catch (failure: Throwable) {
            release(reservation)
            return classifyUploadFailure(failure)
        }
        release(reservation)
        if (!publishCandidate(key, data, candidate)) return TerrainGpuAdmission.FAILED
        replacing?.let(residents::remove)?.let { dispose(it.resource) }
        return TerrainGpuAdmission.ADMITTED
    }

    private fun classifyUploadFailure(failure: Throwable): TerrainGpuAdmission {
        if (failure !is Exception) throw failure
        lastUploadFailure = failure
        return when ((failure as? TerrainGpuUploadException)?.kind) {
            TerrainGpuFailureKind.INVALID_MESH_DATA -> TerrainGpuAdmission.INVALID_MESH_DATA
            TerrainGpuFailureKind.PERMANENT_RESOURCE -> TerrainGpuAdmission.PERMANENT_RESOURCE_FAILURE
            TerrainGpuFailureKind.INVALID_GRAPHICS_CONTEXT -> {
                resourceCreationDisabled = true
                invalidGraphicsContext = true
                TerrainGpuAdmission.INVALID_GRAPHICS_CONTEXT
            }
            TerrainGpuFailureKind.RECOVERABLE_UPLOAD, null -> TerrainGpuAdmission.FAILED
        }
    }

    private fun publishCandidate(key: TerrainMeshRequestKey, data: TerrainMeshData, candidate: R): Boolean {
        try {
            residents.put(TerrainGpuResourceView(key, data, candidate, System.nanoTime()))
            return true
        } catch (failure: Throwable) {
            disposeUnpublishedCandidate(candidate, failure)
            if (failure is Exception) {
                lastUploadFailure = failure
                return false
            }
            throw failure
        }
    }

    private fun disposeUnpublishedCandidate(candidate: R, publicationFailure: Throwable) {
        disposalCount++
        try {
            candidate.close()
        } catch (cleanupFailure: Throwable) {
            lastDisposalFailure = cleanupFailure as? Exception
                ?: IllegalStateException("Unpublished GPU candidate cleanup failed with a non-Exception throwable", cleanupFailure)
            resourceCreationDisabled = true
            admissionDisposalFailed = true
            publicationFailure.addSuppressed(cleanupFailure)
        }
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
            val victim = residents.firstEvictable(replacing, evictable) ?: return null
            residents.remove(victim.key)
            if (!dispose(victim.resource)) {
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
        residents.snapshot().forEach { view ->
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
