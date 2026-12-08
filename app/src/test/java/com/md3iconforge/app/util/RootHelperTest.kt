package com.md3iconforge.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RootHelperTest {

    @Test
    fun `isRootIdOutput detects uid=0 accurately`() {
        assertTrue(RootHelper.isRootIdOutput("uid=0(root) gid=0(root) groups=0(root) context=u:r:ksu:s0"))
        assertFalse(RootHelper.isRootIdOutput("uid=10386(u0_a386) gid=10386(u0_a386)"))
        assertFalse(RootHelper.isRootIdOutput(""))
    }

    @Test
    fun `isUnrecognizedOptionOutput detects unsupported flag messages`() {
        assertTrue(RootHelper.isUnrecognizedOptionOutput("su: unrecognized option '--mount-master'"))
        assertTrue(RootHelper.isUnrecognizedOptionOutput("su: invalid option -- mount-master"))
        assertTrue(RootHelper.isUnrecognizedOptionOutput("Usage: su [OPTION]..."))
        assertFalse(RootHelper.isUnrecognizedOptionOutput("Permission denied"))
        assertFalse(RootHelper.isUnrecognizedOptionOutput(""))
    }
}
