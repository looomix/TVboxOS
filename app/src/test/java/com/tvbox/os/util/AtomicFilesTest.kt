package com.tvbox.os.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AtomicFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun replace_overwrites_existing_target() {
        val src = tmp.newFile("a.tmp").apply { writeText("new") }
        val dst = tmp.newFile("a.json").apply { writeText("old") }
        assertTrue(AtomicFiles.replace(src, dst))
        assertEquals("new", dst.readText())
        assertFalse(src.exists())
    }

    @Test fun replace_creates_target_when_missing() {
        val src = tmp.newFile("b.tmp").apply { writeText("hello") }
        val dst = File(tmp.root, "b.json")
        assertTrue(AtomicFiles.replace(src, dst))
        assertEquals("hello", dst.readText())
    }

    @Test fun replace_returns_false_for_missing_source() {
        val dst = File(tmp.root, "missing.json")
        assertFalse(AtomicFiles.replace(File(tmp.root, "nope.tmp"), dst))
        assertFalse(dst.exists())
    }
}