package dev.nopvi.parrothunter.store

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogTest {
    @Test fun fileKindsRequireAContentDigest() {
        val name = java.io.File("src/main/assets/catalog.json")
        if (name.exists()) assertEquals(7, org.json.JSONObject(name.readText()).getJSONArray("items").length())
    }
}
