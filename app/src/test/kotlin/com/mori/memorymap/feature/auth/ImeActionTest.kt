package com.mori.memorymap.feature.auth

import androidx.compose.ui.text.input.ImeAction
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 phone finding: the keyboard's Search key must run the Search field's callback (it saves recent searches). */
class ImeActionTest {
    @Test
    fun doneAndSearchRunTheFieldCallbackNextAndDefaultDoNot() {
        assertTrue(imeRunsCallback(ImeAction.Done))
        assertTrue(imeRunsCallback(ImeAction.Search))
        assertFalse(imeRunsCallback(ImeAction.Next))
        assertFalse(imeRunsCallback(ImeAction.Default))
    }
}
