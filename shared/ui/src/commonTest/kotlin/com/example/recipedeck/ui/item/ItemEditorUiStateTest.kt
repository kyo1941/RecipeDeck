package com.example.recipedeck.ui.item

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ItemEditorUiStateTest {
    private val onion = item("item-onion", "玉ねぎ")
    private val editor = ItemEditorUiState.startingWith("玉ねき")

    @Test
    fun 登録済みのItemは確かめた表示名のままの間だけ示す() {
        val registered = editor.withDisplayNameChanged("玉ねぎ").alreadyRegistered(onion)

        assertEquals(onion, registered.registeredItem)
        assertNull(registered.withDisplayNameChanged("玉ねぎ2").registeredItem)
    }

    @Test
    fun 登録済みのItemが見つかっても保存の失敗の表示を残す() {
        val found = editor.saveFailed().registeredItemFound(RegisteredItemMatch(editor.displayName, onion))

        assertEquals(onion, found.registeredItem)
        assertEquals(ItemEditorPhase.SaveFailed, found.phase)
    }

    @Test
    fun 打ち直すと名前が要ることと保存の失敗の表示を消す() {
        assertEquals(ItemEditorPhase.Editing, editor.displayNameRequired().withDisplayNameChanged("玉").phase)
        assertEquals(ItemEditorPhase.Editing, editor.saveFailed().withDisplayNameChanged("玉").phase)
    }

    @Test
    fun 保存中は表示名を変えず重ねて保存せず閉じない() {
        val saving = assertNotNull(editor.withDisplayNameChanged("玉ねぎ").saveRequested())

        assertEquals(saving, saving.withDisplayNameChanged("豆腐"))
        assertNull(saving.saveRequested())
        assertEquals(ItemEditorStatus.InProgress(saving), saving.closeRequested())
    }

    @Test
    fun 変更がなければそのまま閉じあれば破棄するかを確かめる() {
        assertEquals(ItemEditorStatus.Finished, editor.closeRequested())

        val changed = editor.withDisplayNameChanged("玉ねぎ")
        val confirming = changed.copy(phase = ItemEditorPhase.ConfirmingDiscard)
        assertEquals(ItemEditorStatus.InProgress(confirming), changed.closeRequested())
        assertEquals(changed, confirming.discardCanceled())
    }
}
