package com.tempo.planner.data

import com.tempo.planner.core.VektorTones
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every bundled Vektor sound has its file in res/raw, and the files stay small. */
class BundledTonesTest {
    @Test fun everyToneHasASmallOggFile() {
        val raw = File("src/main/res/raw")
        VektorTones.all.forEach { t ->
            val f = File(raw, t.res + ".ogg")
            assertTrue("missing ${f.path}", f.isFile)
            assertTrue("${f.name} should be under 64 KB", f.length() in 1..64 * 1024)
        }
    }
}
