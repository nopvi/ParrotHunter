package dev.nopvi.parrothunter.core

import org.junit.Assert.*
import org.junit.Test

class RootExecutorTest {
    @Test fun quotesAreLiteral() {
        val value = "a'b;$(id)\nnext"
        val result = RootExecutor.execute(listOf("/bin/sh", "-c", "printf %s ${RootExecutor.quote(value)}"), 3)
        assertEquals(0, result.exitCode)
        assertEquals(value, result.output)
    }
    @Test fun failuresAreReported() {
        assertEquals(7, RootExecutor.execute(listOf("/bin/sh", "-c", "echo failure; exit 7"), 3).exitCode)
    }
    @Test fun invalidHelpersAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { RootExecutor.helper("x;id") }
    }
}
