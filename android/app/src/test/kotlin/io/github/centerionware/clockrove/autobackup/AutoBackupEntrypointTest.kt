package io.github.centerionware.clockrove.autobackup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoBackupEntrypointTest {
    @Test
    fun usesAssetBundlePathAndRootLibraryFunction() {
        val entrypoint = AutoBackupEntrypoint.create("/data/app/flutter_assets")

        assertEquals("/data/app/flutter_assets", entrypoint.pathToBundle)
        assertEquals("autoBackupMain", entrypoint.dartEntrypointFunctionName)
        // The default root library is where main.dart defines the entrypoint.
        assertNull(entrypoint.dartEntrypointLibrary)
    }
}
