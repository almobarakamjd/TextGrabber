package com.oqod.textgrabber.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionRulesTest {

    /** الحالة التي بلّغ عنها المدير: سطر محدَّد من فقرة طويلة هي عنصر واحد. */
    @Test
    fun `سطر من فقرة طويلة يعد نصا`() {
        val paragraph = Box(40, 300, 1040, 2100)
        val oneLine = Box(60, 900, 1020, 980)
        assertTrue(SelectionRules.isTextHit(paragraph, oneLine))
    }

    @Test
    fun `كلمات قليلة من فقرة طويلة تعد نصا`() {
        val paragraph = Box(40, 300, 1040, 2100)
        val fewWords = Box(500, 1500, 800, 1570)
        assertTrue(SelectionRules.isTextHit(paragraph, fewWords))
    }

    @Test
    fun `عنصر صغير مركزه داخل المربع يعد نصا`() {
        assertTrue(SelectionRules.isTextHit(Box(100, 100, 300, 160), Box(50, 50, 900, 900)))
    }

    @Test
    fun `تلامس حافة لا يعد نصا`() {
        val paragraph = Box(40, 300, 1040, 2100)
        val mostlyOutside = Box(60, 100, 1020, 320)
        assertFalse(SelectionRules.isTextHit(paragraph, mostlyOutside))
    }

    @Test
    fun `عنصر بعيد لا يعد نصا`() {
        assertFalse(SelectionRules.isTextHit(Box(0, 0, 100, 100), Box(200, 200, 400, 400)))
    }

    @Test
    fun `الوضع يتبع وجود النص والصور`() {
        assertEquals(CopyMode.IMAGE, SelectionRules.decideMode(false, true, 1f, 0.35f))
        assertEquals(CopyMode.MIXED, SelectionRules.decideMode(true, true, 0f, 0.35f))
        assertEquals(CopyMode.MIXED, SelectionRules.decideMode(true, false, 0.5f, 0.35f))
        assertEquals(CopyMode.TEXT, SelectionRules.decideMode(true, false, 0.1f, 0.35f))
    }

    @Test
    fun `الوصف يقبل نصا للعناصر الطرفية العامة فقط`() {
        assertTrue(SelectionRules.acceptsDescriptionAsText("android.view.View", 0))
        assertTrue(SelectionRules.acceptsDescriptionAsText("android.widget.TextView", 0))
        assertFalse(SelectionRules.acceptsDescriptionAsText("android.view.View", 2))
        assertFalse(SelectionRules.acceptsDescriptionAsText("android.widget.ImageView", 0))
        assertFalse(SelectionRules.acceptsDescriptionAsText("android.widget.Button", 0))
        assertFalse(SelectionRules.acceptsDescriptionAsText(null, 0))
    }
}
