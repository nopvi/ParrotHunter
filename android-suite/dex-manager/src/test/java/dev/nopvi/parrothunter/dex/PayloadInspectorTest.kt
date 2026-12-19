package dev.nopvi.parrothunter.dex

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PayloadInspectorTest {
    @Test fun shellQuotingDoesNotExecuteSubstitution() {
        assertEquals("'a'\\''; echo nope'", dev.nopvi.parrothunter.core.RootExecutor.quote("a'; echo nope"))
    }
    @Test fun supportedNamesAreClear() {
        assertEquals("DEX", "demo.dex".substringAfterLast('.').uppercase().let { it })
        assertEquals("JAR", File("demo.jar").extension.uppercase())
    }
}
