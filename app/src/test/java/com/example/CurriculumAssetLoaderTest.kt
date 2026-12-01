package com.example

import com.example.model.CurriculumAssetLoader
import com.example.model.X86CurriculumRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class CurriculumAssetLoaderTest {

    @Test
    fun parsesX86RegistersAssetJsonAccurately() {
        val assetFile = File("src/main/assets/x86_registers.json")
            .takeIf { it.exists() }
            ?: File("app/src/main/assets/x86_registers.json")
        val json = assetFile.readText()
        val parsed = CurriculumAssetLoader.parseRegistersJson(json)

        assertEquals(X86CurriculumRepository.REGISTER_CATALOG.size, parsed.size)
        assertEquals("RAX", parsed[0].name64)
        assertEquals("AH", parsed[0].nameHigh8)
        assertNull(parsed[4].nameHigh8)
    }
}
