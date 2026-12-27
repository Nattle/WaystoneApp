package dev.nattle.waystone

import dev.nattle.waystone.core.files.AppFileRef
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.decodeBase64
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID

internal fun withIosPackageFixture(block: suspend (IosPackageLoader, AppFileRef) -> Unit) =
    runTest {
        val path =
            "${NSTemporaryDirectory()}waystone-boundary-${NSUUID.UUID().UUIDString}.zip".toPath()
        FileSystem.SYSTEM.write(path) { write(checkNotNull(fixtureZip.decodeBase64())) }
        val loader = IosPackageLoader()
        try {
            block(loader, AppFileRef(path.toString(), "Boundary.zip", path.toString()))
        } finally {
            FileSystem.SYSTEM.delete(path)
        }
    }

private const val fixtureZip =
    "UEsDBBQAAAAIAIUeRF3zrLIfcAAAALkAAAANAAAAbWFuaWZlc3QuanNvbm3MUQqDMBAE0KvIfusF/NMr9AAybbayqFGSjVQkdzeBaqH4N8wbZieLiammdg7WwG3FWz4aHFNJfZLun3OZbMFrQM9dEJNUZl89v4vqd7DCCax6qnfyiswmZyN+GbGd34+TYkkYlZ2F8s2uuSzGeABQSwMEFAAAAAgAhR5EXS78dX8QAAAADgAAAA4AAABpbWFnZXMvbWFwLmJpbktKLE5VyE0sUEiqLEktBgBQSwMEFAAAAAgAhR5EXQpNiZcVAAAAEwAAABgAAABhbHRlcm5hdGUvaW1hZ2VzL21hcC5iaW5LzClJLcpLLElVyE0sUEiqLEktBgBQSwMEFAAAAAgAhR5EXY1DpH0rAAAAMAAAABAAAABpdGVtcy9pdGVtcy5qc29ui65WykvMTVWyUvIsSc1V0lEqqSwA8Ury09NzUoH85PyU1GKgQCZIujYWAFBLAwQUAAAACACFHkRd1iTTH0cAAABLAAAAEAAAAHNjcmlwdHMvaW5pdC5sdWELKUpMzk4tsnJMSfEsSc0t1lDKBFH6YFIvqzg/T0nTWiGtNC+5JDM/TyEvsSSzLDW+KDUxpVIjXlOhKLWktChPwVwhNS8FAFBLAQIUAxQAAAAIAIUeRF3zrLIfcAAAALkAAAANAAAAAAAAAAAAAACAAQAAAABtYW5pZmVzdC5qc29uUEsBAhQDFAAAAAgAhR5EXS78dX8QAAAADgAAAA4AAAAAAAAAAAAAAIABmwAAAGltYWdlcy9tYXAuYmluUEsBAhQDFAAAAAgAhR5EXQpNiZcVAAAAEwAAABgAAAAAAAAAAAAAAIAB1wAAAGFsdGVybmF0ZS9pbWFnZXMvbWFwLmJpblBLAQIUAxQAAAAIAIUeRF2NQ6R9KwAAADAAAAAQAAAAAAAAAAAAAACAASIBAABpdGVtcy9pdGVtcy5qc29uUEsBAhQDFAAAAAgAhR5EXdYk0x9HAAAASwAAABAAAAAAAAAAAAAAAIABewEAAHNjcmlwdHMvaW5pdC5sdWFQSwUGAAAAAAUABQA5AQAA8AEAAAAA"
