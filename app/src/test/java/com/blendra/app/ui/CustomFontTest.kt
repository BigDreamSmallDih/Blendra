package com.blendra.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomFontTest {
    @Test fun readsTheWeightFromTheFileName() {
        assertEquals(FontStore.Role.REGULAR, FontStore.roleFor("GoogleSans-Regular.ttf"))
        assertEquals(FontStore.Role.MEDIUM, FontStore.roleFor("Google Sans Medium.ttf"))
        assertEquals(FontStore.Role.SEMIBOLD, FontStore.roleFor("GoogleSans-SemiBold.ttf"))
        assertEquals(FontStore.Role.SEMIBOLD, FontStore.roleFor("google_sans_semi_bold.ttf"))
        assertEquals(FontStore.Role.BOLD, FontStore.roleFor("GoogleSans-Bold.ttf"))
        assertEquals(FontStore.Role.REGULAR, FontStore.roleFor("myfont.otf"))
    }

    @Test fun onlyRealFontFilesAreAccepted() {
        fun bytes(vararg head: Int) = ByteArray(64).also { head.forEachIndexed { i, v -> it[i] = v.toByte() } }
        assertTrue(FontStore.looksLikeFont(bytes(0, 1, 0, 0)))
        assertTrue(FontStore.looksLikeFont("OTTO".toByteArray() + ByteArray(60)))
        assertTrue(FontStore.looksLikeFont("true".toByteArray() + ByteArray(60)))
        assertFalse(FontStore.looksLikeFont("<html>".toByteArray() + ByteArray(60)))
        assertFalse(FontStore.looksLikeFont("%PDF".toByteArray() + ByteArray(60)))
        assertFalse(FontStore.looksLikeFont(ByteArray(4)))
        assertFalse(FontStore.looksLikeFont(ByteArray(FontStore.MAX_BYTES + 1)))
    }
}
